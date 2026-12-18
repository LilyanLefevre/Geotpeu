# Geotpeu: notes for Claude sessions

Unofficial Android client (Kotlin, Compose, Material 3) for Stellantis connected EVs. Public repository: never write infrastructure details, credentials, tokens, keystore paths or personal data (VIN, plate, position) in tracked files. Private notes go in `CLAUDE.local.md` (git-ignored).

## Read before acting

- `PRODUCT.md`: users, purpose, principles. Reliability beats features.
- `docs/design-direction.md`: **the binding design contract** ("Voiture plein écran": the car owns the screen, everything else in one bottom sheet; expanding the sheet shrinks the car). Any UI change must respect it. A new look needs the owner's approval through the impeccable process.
- `DESIGN.md`: the design system as built.
- `docs/architecture.md`, `docs/stellantis-api.md`: layering, refresh guarantees, real API field shapes and pitfalls.

## Commands

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
./gradlew assembleDebug lintDebug testDebugUnitTest   # what CI runs
./gradlew installDebug                                # phone over adb
```

`testDebugUnitTest` also regenerates `docs/screenshots/*.png` (Roborazzi with demo data). Commit them when a screen changes.

## Working rules

- Start from the domain model (`domain/`), then data, then UI.
- All network access goes through `VehicleRepository.refresh()`: 25 s ceiling, single-flight, cache validated before it is written, 1 h pause on 503/429.
- Stellantis rate-limits the account (shared with the official app). When testing on the real phone, do not loop refreshes; on a 503, stop.
- UI copy in French (informal *tu*), docs in English.
- The owner prefers testing on their physical phone over adb, not the emulator. With wireless adb, the device serial may end with a dot; target it with `adb -t <transport id>`.
- Releases: tag `vX.Y.Z` and push it; `.github/workflows/release.yml` signs and publishes. The signing key is outside the repository.
- Remote commands (MQTT + OTP soft token) are implemented and verified **offline only** (`docs/remote-commands.md`). **Never send a real command, request an activation SMS or generate an OTP yourself**: the owner does it, next to the car. Tests use fakes and recorded reference vectors; the OTP quota is about 6 per day.
