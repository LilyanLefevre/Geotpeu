# Stellantis Connected Car API: field notes

What Geotpeu relies on, learned from [psa_car_controller](https://github.com/flobz/psa_car_controller), the Home Assistant integration [stellantis_vehicles](https://github.com/andreadegiovine/homeassistant-stellantis-vehicles), and testing against a real account. This API is not public and can change without notice.

## Brands

| Brand | Official app package | IDP host | Redirect scheme | Realm |
|---|---|---|---|---|
| Peugeot | `com.psa.mym.mypeugeot` | `idpcvs.peugeot.com` | `mymap` | `clientsB2CPeugeot` |
| Citroën | `com.psa.mym.mycitroen` | `idpcvs.citroen.com` | `mymacsdk` | `clientsB2CCitroen` |
| DS | `com.psa.mym.myds` | `idpcvs.driveds.com` | `mymdssdk` | `clientsB2CDS` |
| Opel | `com.psa.mym.myopel` | `idpcvs.opel.com` | `mymopsdk` | `clientsB2COpel` |

Source of truth in code: `Brand` in [`StellantisConfig.kt`](../app/src/main/java/com/lilyan/geotpeu/data/StellantisConfig.kt).

## Client credentials (client_id / client_secret)

OAuth has two identities: the **client** (the app) and the **user**. The API only accepts the official apps as clients, so Geotpeu presents itself with the official app's credentials. Those credentials are the same for every user of a given country, and they ship inside the public APK:

1. `res/raw/cultures.json` maps a country to its locale: `"FR": { "languages": ["fr_FR"], ... }`.
2. `res/raw-fr-rFR/parameters.json` contains `cvsClientId` and `cvsSecret`.

There are two different credential sets across the 59 countries, so the country lookup matters. `BrandAppCredentials` reads these files straight from the installed official app's APK (`ApplicationInfo.sourceDir` plus split APKs). Android lets any app read another app's APK, but not its private data. The manifest declares a `<queries>` entry per official package, for package visibility on Android 11+.

This is not a vulnerability: a mobile app cannot keep a secret ([RFC 8252](https://www.rfc-editor.org/rfc/rfc8252) treats it as a *public client*). Security rests on the user's login, PKCE and the redirect. The client credentials only identify the app.

## OAuth2 authorization code + PKCE

- Authorize: `https://<idp>/am/oauth2/authorize?client_id=…&redirect_uri=<scheme>://oauth2redirect/<country>&response_type=code&scope=openid profile&state=…&code_challenge=…&code_challenge_method=S256`
- Token: `POST https://<idp>/am/oauth2/access_token` with `Authorization: Basic base64(client_id:client_secret)`, form body `grant_type=authorization_code`, `code` (36 characters), `redirect_uri`, `code_verifier`.
- Refresh: same endpoint, `grant_type=refresh_token`, `scope=openid profile`, `refresh_token`. The IDP may rotate the refresh token; keep the new one when present.
- An `invalid_client` response means the client credentials are wrong (typically the user's email typed in place of the `client_id`).
- The official app registers the same redirect scheme, so Android may ask which app should open the redirect. The user must pick Geotpeu.

## Read API

Base URL `https://api.groupe-psa.com/connectedcar/v4`. Every call carries:

- query `client_id=<client_id>`
- `Authorization: Bearer <access_token>`
- `x-introspect-realm: <realm>`
- `Accept: application/hal+json`

| Endpoint | Used for |
|---|---|
| `GET /user/vehicles` | `_embedded.vehicles[]`: `id`, `vin`, `label`, `brand`, `motorization`, `pictures[]` (official renders of the exact car) |
| `GET /user/vehicles/{id}/status` | the status payload below |

Without credentials the gateway answers `401 Invalid client id or secret`; with a valid client but a bad token, `401 Cannot pass the security checks`.

### Status payload: two formats

Vehicles and API versions differ. The mapper ([`ChargeStateMapper.kt`](../app/src/main/java/com/lilyan/geotpeu/data/ChargeStateMapper.kt)) accepts both, and the tests use one real payload of each ([`app/src/test/resources`](../app/src/test/resources)).

| Information | Current format | Legacy format |
|---|---|---|
| Charge level, range | `energies[type=Electric].level`, `.autonomy` | `energy[type=Electric].level`, `.autonomy` |
| Charging | `energies[…].extension.electric.charging` | `energy[…].charging` |
| Battery health (SoH) | `energies[…].extension.electric.battery.health.capacity` | `energy[…].battery.health.capacity` (often absent) |
| Timestamp | `energies[…].createdAt` or `updatedAt` | `energy[…].updatedAt` |
| Climate | `preconditioning.airConditioning.status` | `preconditionning.airConditioning.status` (sic, two n) |
| Lock | `doorsState.lockedStates[]` | `doorsState.lockedState[]` |

Common fields: `doorsState.opening[]` (`identifier` Driver/Passenger/RearLeft/RearRight/Trunk, `state` Open/Closed), `odometer.mileage`, `environment.air.temp`, `kinetic.moving`, `lastPosition.geometry.coordinates` (GeoJSON order: **longitude, latitude**, altitude).

Pitfalls:

- `battery.voltage` is the **12 V battery level in percent**, not volts (values like 83.5 or 99).
- `charging.status` is one of `InProgress`, `Stopped`, `Finished`, `Failure`, `Disconnected`, and `Disconnected` is also reported when the car is plugged in but idle. Use `charging.plugged` to tell them apart.
- `remainingTime` is an ISO-8601 duration (`PT1H25M`), relative to when the car reported, not to when the app fetched.
- The car reports on its own schedule: a successful call can return data that is hours, even days, old. Always show the car's timestamp.

### Observed on a 2026 Peugeot e-208 (December 2026)

- The status carries **both** formats at once (`energy[]` and `energies[]`, `preconditioning` and `preconditionning`).
- **No `doorsState` at all**: locks and openings are not reported over REST for this car. They arrive over MQTT (which the Home Assistant integration uses). Geotpeu says so instead of guessing.
- `battery.health` has `resistance` only (90 % here), no `capacity`. Community tools (psa_car_controller, Home Assistant) show `resistance` as "SoH". Geotpeu shows capacity when present, otherwise resistance labelled "(résistance)". A resistance-based figure tends to stay near 100 % and overstates the battery's condition: a Home Assistant user reported 100 % resistance against 94 % capacity on the same car.
- Extra fields not used yet: `energies[].extension.electric.battery.load.{capacity, residual}` (kWh), `kinetic.speed`, `alarm.status.activation`, `ignition.type`.
- `/user/vehicles` has no `label`: the vehicle name falls back to the brand.
- `pictures[]` lists 12 configurator renders: `https://visuel3d-secure.<brand>.com/V3DImage.ashx?client=…&back=0&format=png&version=<LCDV>&color=…&trim=…&OPT…&view=NNN`. `back=0` means a transparent background. **Views 001–009 are exterior** (006 is a three-quarter front, 003 the side profile, 005 the rear), **010–012 are interior cutaways**. The server sometimes answers 404 for every view, then recovers a few hours later. Geotpeu keeps only exterior views (three-quarter front first), tries them in turn, shows its drawn silhouette meanwhile, and re-checks the vehicle at most once a day.
- The first call after a while often gets `401` and succeeds after the automatic token refresh.

Debug builds log the **shape** of each successful response (field names and types, never values) under the `Geotpeu` tag, which is how these notes were gathered without exposing data.

## Rate limiting

Stellantis limits calls per **account**, and the official app shares that account. When the limit is hit, `/user/vehicles` and the status endpoint answer **503 Service Temporarily Unavailable** (an nginx HTML page behind the gateway), and the official app shows a "too many remote commands" warning. Retrying extends the block. Geotpeu pauses every call for one hour on 503/429 and shows when it will resume.

## Remote commands (not implemented yet)

Commands such as climate, charge start/stop, charge limit, lock, horn, lights and wake-up go through Stellantis MQTT, not the REST API. They require a one-time activation by SMS code plus the brand app PIN, which produces an OTP secret. psa_car_controller (`psa/RemoteClient.py`, `psa/otp/`) and the Home Assistant integration (`client/psa/otp`, `mqtt_event.py`) are the references for a Kotlin port. The remote access token comes from `POST /connectedcar/v4/virtualkey/remoteaccess/token`.
