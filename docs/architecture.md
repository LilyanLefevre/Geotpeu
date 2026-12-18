# Architecture

Geotpeu is a single-module Android app written in Kotlin. The code follows a small, strict layering: a pure **domain** model with no Android dependency, a **data** layer that talks to Stellantis, and two presentation surfaces, the **app** (Compose) and the **home-screen widget** (Glance).

```
app/src/main/java/com/lilyan/geotpeu/
├── domain/   VehicleSnapshot, ChargeState, VehicleInfo, VehicleRepository, RefreshError, VehicleCommand, VehicleControl
├── data/     StellantisAuth, ConnectedCarApi, StatusDto + mapper, StellantisVehicleRepository,
│             SessionStore (encrypted), BrandAppCredentials, VehiclePictureStore, ChargeNotifier,
│             ChargeLimiter, AppGraph (manual DI)
│   └── remote/  StellantisRemoteControl, RemoteCommands, InWeboOtp + OtpCrypto, RemoteApi, PahoCommandChannel
├── ui/       MainActivity, VehicleViewModel, DashboardScreen, CarStage, ControlsScreen, TopViewCar,
│             LoginScreen, Theme, Format
└── widget/   ChargeWidget (Glance), RefreshWorker, CommandWorker (WorkManager)
```

## Layers and dependencies

```mermaid
flowchart TB
    subgraph Presentation
        UI["ui/<br/>MainActivity · VehicleViewModel<br/>DashboardScreen · LoginScreen"]
        W["widget/<br/>ChargeWidget · RefreshWorker"]
    end
    subgraph Domain["domain/ (pure Kotlin)"]
        R[["VehicleRepository"]]
        C[["VehicleControl"]]
        M["VehicleSnapshot · ChargeState<br/>VehicleInfo · RefreshError"]
    end
    subgraph Data
        Repo["StellantisVehicleRepository"]
        API["ConnectedCarApi"]
        Auth["StellantisAuth<br/>(OAuth2 + PKCE)"]
        Store["SessionStore<br/>(DataStore + AES-GCM Keystore)"]
        Pic["VehiclePictureStore"]
        Creds["BrandAppCredentials"]
    end
    UI --> R & C
    W --> R
    R -.implemented by.-> Repo
    Repo --> API & Store & Pic
    API --> Auth --> Store
    UI --> Creds
    API -->|HTTPS| S[(Stellantis<br/>Connected Car API v4)]
    Auth -->|HTTPS| IDP[(Brand IDP<br/>idpcvs.*)]
```

- **Domain** types are immutable data classes and sealed hierarchies. A missing API field is `null`, never a crash, so the UI can state "not provided" honestly.
- **`AppGraph`** wires everything by hand. One graph is shared by the activity, the widget and the worker; there is no DI framework to learn.
- **Interfaces exist only where there are two implementations or a real seam**: `VehicleRepository` (Stellantis today, a self-hosted relay one day) and `VehicleControl` (`StellantisRemoteControl`, see [remote-commands.md](remote-commands.md)), plus test seams for the network edges of the command path (`CommandChannel`, `RemoteBackend`, `OtpEngine`, `OtpTransport`).

## Refresh: never an infinite load

Every refresh goes through `StellantisVehicleRepository.refresh()`. The app's pull-to-refresh, the resume-from-background refresh, the widget tap and the periodic worker all call it, so its guarantees hold everywhere.

```mermaid
sequenceDiagram
    autonumber
    participant Caller as App / Widget / Worker
    participant Repo as StellantisVehicleRepository
    participant Store as SessionStore
    participant API as ConnectedCarApi
    Caller->>Repo: refresh()
    Repo->>Store: pausedUntil?
    alt rate-limit pause active
        Repo-->>Caller: RateLimited(until), no network call
    else
        Note over Repo: single-flight: a concurrent caller<br/>awaits the same result
        Repo->>API: (vehicles, once) + status, within a 25 s ceiling
        alt 200 and the JSON maps
            Repo->>Store: save raw status (encrypted)
            Repo-->>Caller: Success(snapshot)
        else 503 / 429
            Repo->>Store: pausedUntil = now + 1 h
            Repo-->>Caller: RateLimited(until)
        else timeout / offline / 401 / other
            Repo-->>Caller: Timeout / Offline / NotAuthenticated / Server
        end
    end
```

| Guarantee | Where |
|---|---|
| Cache shown instantly | `lastKnown` reads the encrypted raw status from DataStore; no network |
| Hard time limit | OkHttp connect 8 s, read 12 s, call 15 s; whole refresh 25 s (`withTimeout`) |
| No duplicate calls | single-flight `CompletableDeferred` in the repository |
| A bad response never replaces a good cache | the raw JSON is mapped **before** it is saved |
| Clear errors | `RefreshError` → French message in `Format.error`, with a Retry button |
| Don't make throttling worse | 503/429 arm a 1 h pause honoured by every caller; the worker never retries it |
| Data age always visible | header ("relevé il y a 2 min"), footer (car time and app time), widget |

The app refreshes on resume only when the data is older than 2 minutes; the worker runs every 15 minutes (WorkManager's minimum) with a network constraint.

## Login

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant App as Geotpeu
    participant Off as Official app APK<br/>(MyPeugeot…)
    participant B as Browser
    participant IDP as Brand IDP
    App->>Off: read cultures.json + raw-<lang>-r<COUNTRY>/parameters.json
    Off-->>App: client_id, client_secret (the app's, not the user's)
    App->>App: PKCE verifier + state, saved encrypted
    App->>B: open /am/oauth2/authorize?client_id&redirect_uri=<scheme>://oauth2redirect/<country>&code_challenge
    U->>B: brand email + password
    B-->>App: <scheme>://oauth2redirect/fr?code=…&state=…
    App->>IDP: POST /access_token (Basic client_id:secret, code, code_verifier)
    IDP-->>App: access_token (≈1 h) + refresh_token
    Note over App: later calls refresh the access token silently
```

See [stellantis-api.md](stellantis-api.md) for the details behind each step.

## State on screen

`VehicleViewModel` combines five flows (session, cached snapshot, vehicle identity, control readiness and transient UI state) into one `UiState`. The screen is a pure function of that state, which is what makes the [screenshot tests](../app/src/test/java/com/lilyan/geotpeu/ui/ScreenshotTest.kt) possible.

```mermaid
stateDiagram-v2
    [*] --> Disconnected
    Disconnected --> Plugged: plugged, idle
    Plugged --> Charging: InProgress
    Disconnected --> Charging: InProgress
    Charging --> Finished
    Charging --> Plugged: Stopped
    Charging --> Failure
    Finished --> Disconnected: unplugged
    Failure --> Plugged
```

`ChargingStatus.Charging` carries the remaining time, the rate in km/h and the speed (slow or quick); `ChargeState.estimatedEnd()` derives the end time from when the car reported, not from when the app fetched.

## Security and privacy

- Session, tokens, app credentials and the last raw status (it contains the car's position) are stored in DataStore, encrypted with AES-GCM using a key that never leaves the Android Keystore. `allowBackup` is off.
- No secret and no infrastructure detail is in the repository. Release signing material lives outside the repo and in GitHub Actions secrets.
- Logs on API errors contain the path, the HTTP code and a truncated body, never the token.

## Testing

| Test | What it protects |
|---|---|
| `ChargeStateMapperTest` | Both real payload formats (current `energies[].extension`, legacy `energy[]`), the `preconditionning` typo, `lockedStates`, 12 V level, tolerant to missing fields |
| `BrandAppCredentialsTest` | Locating credentials per country inside the official APK |
| `VehiclePictureStoreTest` | Background removal of the official render (flood fill from the edges keeps white bodywork) |
| `ScreenshotTest` | Renders the real screens (Robolectric, native graphics) with demo data into [`docs/screenshots`](screenshots) |

CI runs lint and all unit tests on every push and pull request, and publishes a JUnit report.
