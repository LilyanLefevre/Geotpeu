# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Owners of a Stellantis electric car (Peugeot, Citroën, DS, Opel) who already have the brand's official app (MyPeugeot, MyCitroën, MyDS, MyOpel) and are tired of waiting on it. The first user is the author, with a Peugeot e-208. Typical moments: glancing at the charge level from the home screen or the app before leaving, checking when charging will finish, verifying the car is locked, starting the climate before a winter drive.

## Product Purpose

A fast, reliable unofficial client for the Stellantis Connected Car API. It shows everything the API knows about the car (charge, range, charging state and end time, battery health, mileage, climate, locks, openings, 12 V battery, outside temperature, moving or parked, position) and, as a later step, sends remote commands (climate, start/stop charge, charge limit, lock/unlock, horn, lights, wake-up). Success means the user never stares at an endless spinner: the last known state shows instantly, every network action is bounded in time, and failures are stated clearly with a retry.

## Positioning

Reliability over feature breadth, compared with the official apps. The official app loads indefinitely and hides staleness; Geotpeu always shows cached data immediately, always shows the age of the data, times out everything (25 s maximum for a refresh), and backs off when Stellantis throttles the account instead of hammering it. App first, home-screen widget second.

## Operating Context

- One-handed phone use, often outdoors or in a car park, sometimes in low light; also the home-screen widget.
- The car reports state on its own schedule: data can be hours old even when the API call just succeeded. Two ages matter: when the car reported, and when the app fetched.
- Stellantis rate-limits each account (shared with the official app) and answers 503 while throttled; the app pauses calls for 1 h.
- Login is a one-time OAuth flow in the browser; app credentials (client_id/secret) are read from the official brand app installed on the phone.

## Capabilities and Constraints

- Kotlin, Jetpack Compose, Material 3 with Material You dynamic color, follows system light/dark. minSdk 26, targetSdk 35. Glance widget, WorkManager refresh every 15 min.
- Read API working (OAuth + PKCE, `/user/vehicles`, `/user/vehicles/{id}/status`); remote commands not yet implemented (MQTT + SMS OTP + PIN activation pending). Command buttons exist but are disabled until then.
- Vehicle picture: the official render of the exact car (model and color) comes from `/user/vehicles` → `pictures[]`; cached locally. A neutral drawn fallback is needed when absent or offline before first download.
- Multi-brand: brand chosen at login (Peugeot, Citroën, DS, Opel); vehicle name comes from the API, never hard-coded.
- UI language: French. Repository documentation: English.
- No secrets or infrastructure details in the public repository.

## Brand Commitments

- Name: Geotpeu. Unofficial: must not imitate Stellantis or brand logos, names as marks, or official app identity.
- Voice: short, plain French, tutoiement, factual about errors ("Stellantis ne répond pas", not "Oups").

## Evidence on Hand

- No real screenshots of the car data yet (API throttled at the time of writing). README screenshots must use clearly fake demo data, never the author's position, VIN or plate.
- Real API field shapes: `app/src/test/resources/status_*.json` (sourced from psa_car_controller and the Home Assistant stellantis_vehicles integration).

## Product Principles

1. Never an infinite load: show cache now, bound every call, explain every failure, offer retry.
2. Always say how old the data is.
3. Don't make things worse: respect Stellantis rate limits, never retry in a loop.
4. Glanceable first: the charge level and charging state read in one second; details follow.
5. Honest controls: an action that isn't available says why instead of pretending.

## Accessibility & Inclusion

Follow Android accessibility basics: TalkBack labels on every control and value, touch targets at least 48 dp, contrast WCAG AA in both themes, respect system font scaling and reduced motion.
