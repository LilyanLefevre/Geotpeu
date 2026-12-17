# Contributing to Geotpeu

Thanks for your interest. Geotpeu is a small personal project, and contributions that keep it **reliable, honest and simple** are welcome.

## Before you start

Read these first. They are short and they are binding:

1. [`PRODUCT.md`](PRODUCT.md): who the app is for and its principles (never an infinite load, always show data age, respect Stellantis rate limits).
2. [`docs/design-direction.md`](docs/design-direction.md): the design contract. Every UI change must fit it.
3. [`docs/architecture.md`](docs/architecture.md) and [`docs/stellantis-api.md`](docs/stellantis-api.md): how the code is organised and what the API really returns.

## Setup

- JDK 17 and the Android SDK (platform 35).
- A `local.properties` file with `sdk.dir=/path/to/Android/sdk`. Android Studio creates it for you.
- The Gradle wrapper is committed, so there is nothing else to install.

```bash
./gradlew assembleDebug            # debug APK (application id com.lilyan.geotpeu.debug)
./gradlew testDebugUnitTest        # unit + screenshot tests, regenerates docs/screenshots
./gradlew lintDebug                # Android lint (errors fail the build)
./gradlew installDebug             # install on a connected device (adb)
```

The debug build has its own application id, so it can sit next to a release install on the same phone.

## Conventions

- **Domain first.** New information starts as a domain type in `domain/` (pure Kotlin, no Android), then the DTO and mapper in `data/`, then the UI. A missing API field maps to `null`, never to a crash.
- **Every network path is bounded.** Go through `VehicleRepository.refresh()`; do not add calls that bypass its timeout, single-flight and rate-limit pause.
- **Interfaces only at real seams.** No abstraction with a single implementation unless it marks a planned second one.
- **Language.** UI text in French, short and factual, with informal *tu*. Code comments may be French. Documentation is in English.
- **No secrets, no personal data.** Never commit credentials, tokens, keystores, a real VIN, plate or position. App credentials are read on the device and stored encrypted.
- **Tests.** Mapper or parser changes come with a test using a realistic payload in `app/src/test/resources`. A UI change updates `ScreenshotTest` when it changes what a screen shows.

## Testing against the real API

Stellantis rate-limits each account, and the official app shares that limit. While testing on a phone, avoid refresh loops. If you get 503 responses, stop and wait; the app pauses itself for one hour.

## Pull requests

- Keep them focused, and describe what changed and how you verified it (unit tests, screenshots, device).
- CI must be green: lint, unit tests, and a debug APK build.
- For visible changes, include the regenerated screenshots from `docs/screenshots`.

## Releases (maintainer)

Tag `vX.Y.Z` on `main` and push the tag. The [Release workflow](.github/workflows/release.yml) builds and signs the APK (R8-minified, version taken from the tag), verifies the signature and publishes a GitHub Release with the APK and its SHA-256. The signing key never leaves the maintainer's machine and the repository secrets.
