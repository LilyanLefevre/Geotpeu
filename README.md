# Geotpeu

[![CI](https://github.com/LilyanLefevre/Geotpeu/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/LilyanLefevre/Geotpeu/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/LilyanLefevre/Geotpeu?sort=semver)](https://github.com/LilyanLefevre/Geotpeu/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)

**A fast, reliable, unofficial Android app for Stellantis electric cars (Peugeot, Citroën, DS, Opel).** Your car's charge, range, charging end time, locks and more, shown instantly from cache with how old the data is. It is built because the official app loads forever.

<p align="center">
  <img src="docs/screenshots/dashboard-light.png" width="240" alt="Dashboard, light theme: the car, 64 % charge, 231 km range, charging state and end time, command buttons">
  <img src="docs/screenshots/dashboard-details.png" width="240" alt="Dashboard with the sheet expanded: climate, 12 V battery, battery health, temperature, mileage, position">
  <img src="docs/screenshots/controls-light.png" width="240" alt="Remote commands page: top view of the car, locked, climate airflow and charging cable, list of commands">
</p>

<sub>Screenshots are rendered from the real screens with demo data (see <a href="app/src/test/java/com/lilyan/geotpeu/ui/ScreenshotTest.kt">ScreenshotTest</a>). In the app, the drawn silhouette is replaced by the official render of your exact car.</sub>

> [!NOTE]
> Geotpeu is an independent project. It is not affiliated with, endorsed by or supported by Stellantis or any of its brands. It uses the same private API as the official apps, which may change at any time.

## Features

**Everything the API knows about your car**
- Charge level and range, with a charge bar.
- Charging state: plugged, charging (slow or quick, km/h gained, **estimated end time**), finished, failure.
- Lock state and open doors or trunk, highlighted when something is open.
- Climate, 12 V battery level, battery health (capacity-based SoH when the car provides it, otherwise the resistance-based figure, labelled as such), outside temperature, moving or parked, mileage, position (opens in your maps app).
- The official picture of **your** car (exact model and colour, exterior view), from Stellantis' configurator renders.
- Rename your car (the API often gives no model name).
- Optional **notifications** when the charge reaches 80 % and when charging finishes.

**Reliability first**
- The last known state appears **immediately** from an encrypted cache.
- Every network call is bounded: a refresh can never take more than 25 s.
- Clear error messages with a **Retry** button: offline, timeout, session expired, server error.
- The **age of the data** is always visible: when the car reported and when the app fetched.
- Rate-limit aware: when Stellantis throttles the account (HTTP 503), the app pauses for one hour instead of making it worse.

**Android, properly**
- Material 3 with **Material You** dynamic colours, light and dark following the system.
- Two home-screen widgets (Glance), resizable: **Charge** (compact) and **Voiture** (with the car picture), with four layouts from 2×1 to 4×2. They refresh about every 15 minutes in the background (Android's minimum; battery saving may delay it), immediately whenever the app gets new data, and always show the time the car reported.
- Adaptive icon, including a themed (monochrome) icon on Android 13+.

**Remote commands**
- Climate on/off, charge now/stop, delayed-charge time, charge limit, lock/unlock (with confirmation), horn, lights, wake-up.
- A dedicated **"Plus" page** with a top view of your car, painted in its real colour and animated from its state: locks, doors and trunk, climate airflow, the charging cable, headlights and horn after a command.
- The **essential buttons on the large widget** (climate, charge, lock; never unlock from the home screen).
- One-time activation with the SMS code and your official app's PIN. Details, safety rules and how it was verified are in [docs/remote-commands.md](docs/remote-commands.md). Verified offline against the reference implementation; **not yet tried on a real car**.

## Install

1. Download `geotpeu-vX.Y.Z.apk` from the [latest release](https://github.com/LilyanLefevre/Geotpeu/releases/latest). Each release is signed and comes with its SHA-256.
2. Open it on your phone and allow installation from your browser or file manager.
3. Keep the official app of your brand (MyPeugeot, MyCitroën, MyDS or MyOpel) installed: Geotpeu reads its app credentials from it.

Development builds from every commit are available as the `geotpeu-debug-apk` artifact of the [CI runs](https://github.com/LilyanLefevre/Geotpeu/actions/workflows/build.yml).

## First launch

<img src="docs/screenshots/login-light.png" width="200" align="right" alt="Login screen: brand, country, read credentials from MyPeugeot, sign in with Peugeot">

1. Pick your **brand** and **country**.
2. Tap **Lire depuis MyPeugeot** (or your brand's app). Geotpeu reads the *app's* OAuth credentials (`client_id` / `client_secret`, not yours) from the installed official app and stores them encrypted. You can also enter them by hand.
3. Tap **Se connecter**: your brand's login page opens in the browser. Use your usual email and password.
4. Back in the app (if Android asks which app should open the link, choose Geotpeu), your car appears.
5. Optionally add the widget to your home screen.

<br clear="right">

## How it works

| | |
|---|---|
| [Architecture](docs/architecture.md) | Layers, refresh guarantees, login flow, state model, tests (with diagrams) |
| [Remote commands](docs/remote-commands.md) | Activation (SMS + PIN, OTP soft token), MQTT protocol, every command's payload and answers, safety rules, offline verification |
| [Stellantis API notes](docs/stellantis-api.md) | Endpoints, OAuth + PKCE, where the app credentials come from, the two payload formats and their pitfalls, rate limiting |
| [Design direction](docs/design-direction.md) | The binding design contract: why the car owns the screen, and the rules every screen follows |
| [PRODUCT.md](PRODUCT.md) / [DESIGN.md](DESIGN.md) | Product truth and the design system as built |

**Stack:** Kotlin 2.1, Jetpack Compose (Material 3), Glance, WorkManager, DataStore + Android Keystore (AES-GCM), OkHttp, kotlinx.serialization. minSdk 26, targetSdk 35. No DI framework: one hand-written `AppGraph`.

## Build

```bash
./gradlew assembleDebug lintDebug testDebugUnitTest
```

JDK 17 and the Android SDK are required, and the Gradle wrapper is committed. `testDebugUnitTest` runs the mapper, credential and picture tests, plus the screenshot tests that regenerate `docs/screenshots`.

**CI** ([build.yml](.github/workflows/build.yml)) runs lint, the unit tests (results published as a JUnit report on each run) and builds a debug APK on every push and pull request. **Releases** ([release.yml](.github/workflows/release.yml)) are built from a `vX.Y.Z` tag: tests, then an R8-minified release APK signed with a key kept out of the repository, then signature verification and a GitHub Release.

See [CONTRIBUTING.md](CONTRIBUTING.md) to contribute.

## Credits

The API knowledge comes from [flobz/psa_car_controller](https://github.com/flobz/psa_car_controller) and [andreadegiovine/homeassistant-stellantis-vehicles](https://github.com/andreadegiovine/homeassistant-stellantis-vehicles). Thank you.

## License

[MIT](LICENSE)
