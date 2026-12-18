# Remote commands

Geotpeu can send every remote command the Stellantis connected-car platform exposes to third-party clients: climate, charge start/stop, delayed-charge time, an app-side charge limit, lock and unlock, horn, lights and wake-up. They go through **MQTT**, a channel separate from the read-only REST API, after a **one-time activation** on the phone.

> [!IMPORTANT]
> The command path has been verified offline only: reference vectors, a replayed protocol transcript and a fake MQTT broker (see [Verification](#verification)). It has **not yet been exercised against a real car**. The first real test must be done next to the car, following [First real test](#first-real-test).

The port follows [psa_car_controller](https://github.com/flobz/psa_car_controller) (`psa/RemoteClient.py`, `psa/mqtt_request.py`, `psa/otp/`) and the Home Assistant integration [stellantis_vehicles](https://github.com/andreadegiovine/homeassistant-stellantis-vehicles) (`client/psa/otp/`, `coordinator.py`, `client.py`).

## How it works

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant App as Geotpeu
    participant API as api.groupe-psa.com
    participant OTP as otp.mpsa.com (inWebo)
    participant MQ as mwa.mpsa.com:8885 (MQTT/TLS)
    participant Car
    Note over U,OTP: One-time activation
    App->>API: GET /applications/cvs/v4/mauv/car-associations
    API-->>App: customer id (AP-…)
    App->>API: POST /applications/cvs/v4/mobile/smsCode
    API-->>U: SMS code
    U->>App: SMS code + official-app PIN
    App->>OTP: ActionSetup (code) → Kiw, Kfact
    App->>OTP: ActionFinalize (Kma, PIN encrypted with Kiw) → K0, K1, ms key
    App->>OTP: ActionFinalize (mode ms: secret exchanged) → soft token ready
    Note over App,Car: Each command
    App->>OTP: ActionSetup / ActionFinalize → one-time password (≤ 6 per day)
    App->>API: POST /connectedcar/v4/virtualkey/remoteaccess/token (password = OTP, or refresh_token)
    API-->>App: MQTT access token (~15 min) + refresh token
    App->>MQ: CONNECT user IMA_OAUTH_ACCESS_TOKEN, password = token
    App->>MQ: PUBLISH psa/RemoteServices/from/cid/<customer>/<Service>
    MQ->>Car: command
    MQ-->>App: psa/RemoteServices/to/cid/<customer>/… 901 (waking up) … 0 (done)
    MQ-->>App: psa/RemoteServices/events/MPHRTServices/<VIN> (locks, charge…)
```

- **Activation** stores an encrypted "soft token" on the phone (`OtpState`: device id, keys, secret, PIN). It is the equivalent of psa_car_controller's `otp.bin`. Losing it only means activating again.
- **Tokens**: the MQTT access token is reused while valid, then renewed with the refresh token. A new one-time password is generated only when the refresh token is rejected. Stellantis allows about **6 OTP codes per 24 h**, and Geotpeu refuses to exceed that.
- **One command at a time.** The MQTT connection is opened on demand, used, and closed. The final answer can take up to about 2 minutes when the car has to wake up, so the timeout is 150 s.

## Commands

| Command | Service | `req_parameters` |
|---|---|---|
| Climate on / off | `/ThermalPrecond` | `{"asap":"activate"\|"deactivate","programs":{program1…4}}`, which re-sends the car's existing climate schedules so they are not wiped |
| Charge now | `/VehCharge` | `{"program":{"hour":H,"minute":M},"type":"immediate"}`, with H:M = the current delayed-charge time |
| Stop charge | `/VehCharge` | same, with `"type":"delayed"` (the API stops a charge by switching back to delayed charging) |
| Delayed charge at H:M | `/VehCharge` | `{"program":{"hour":H,"minute":M},"type":"delayed"}` |
| Lock / unlock | `/Doors` | `{"action":"lock"\|"unlock"}` |
| Horn | `/Horn` | `{"nb_horn":"2","action":"activate"}` |
| Lights | `/Lights` | `{"duration":"10","action":"activate"}` |
| Wake up | `/VehCharge/state` | `{"action":"state"}` |
| Charge limit | none | app-side: when a refresh shows the car charging at or above the limit, Geotpeu sends "stop charge" once, as Home Assistant does |

The envelope is `{"access_token","customer_id","correlation_id","req_date","vin","req_parameters"}`, with `correlation_id` = UUID without dashes + UTC `yyyyMMddHHmmssSSS`, and `req_date` in UTC.

If the delayed-charge time is unknown, charge commands are **refused before sending**, rather than overwriting the user's schedule with an invented time.

### Answers

| Code | Meaning | Geotpeu |
|---|---|---|
| `0`, `1` | done | success; the expected state is shown until the car reports a newer state |
| `900`, `903` | in progress | keep waiting |
| `901` | car waking up | "La voiture se réveille…" |
| `400` | MQTT token rejected | new token, re-send once |
| `400` + `no.matching.service.key` | command not available for this car | clear message |
| `300` | car did not answer | "La voiture n'a pas répondu à temps" |
| other + `resp_data` | refused, with a reason | e.g. "Refusé : une porte est ouverte", "La climatisation est déjà en marche" |

MQTT events (`doors_locking_state` 1/7 locked, 0/3 unlocked) give the lock state of cars that don't report it over REST.

## Safety

- **Unlock always asks for confirmation** in the app, and is **not available from the home-screen widget**.
- Nothing is retried automatically except one re-send after a token refusal. Widget commands are never retried by WorkManager.
- The OTP quota guard prevents locking the account out.
- The charge limit is off by default. When on, it is checked at refresh pace (about 15 min), so charging may overshoot by a few percent.

## Verification

None of these checks contacts Stellantis, the OTP server or the car.

| Test | What it proves |
|---|---|
| `OtpCryptoTest` | RSA-OAEP (SHA-256, e = 0x11) in both directions, AES-ECB, KMA, challenge responses, the custom base-36 and the final OTP code all match vectors generated **by the reference Python code** (pycryptodome 3.20, fixed randomness) |
| `InWeboOtpTranscriptTest` | A full activation, `ms` secret exchange and code generation, recorded with the reference `otp.py` against a simulated inWebo server with its own RSA keys: the Kotlin port sends **exactly the same 5 requests** and produces the same code |
| `RemoteCommandsTest` | Every service, payload and envelope, climate-schedule preservation, refusal without a delayed-charge time, answer-code mapping |
| `StellantisRemoteControlTest` | Activation flow, token reuse, refresh and OTP fallback, the 6-per-day guard, re-send after `400`, wake-up progress, refusal and timeout, using a fake broker, fake backend and fake OTP engine |

The vectors live in `app/src/test/resources/otp_vectors.json` and `otp_transcript.json`. The RSA keys in them were generated for the tests and protect nothing.

## First real test

Do it next to the car, with the official app at hand:

1. In Geotpeu, go to **Plus → Recevoir le code par SMS**, then enter the SMS code and the official app's 4-digit PIN.
2. Start with harmless commands: **Réveiller la voiture**, then **Appel de phares**.
3. Then **Verrouiller**, check the car, and **Déverrouiller** (with confirmation).
4. Then climate on and off, and charge commands while plugged in.
5. If anything fails, debug builds log the MQTT answer codes under the `Geotpeu` tag (never the tokens).
