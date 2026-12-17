---
version: 1
slug: "com-lilyan-geotpeu-ui-dashboardscreen-kt-dc4207a8"
primary_target: "app/src/main/java/com/lilyan/geotpeu/ui/DashboardScreen.kt"
related_targets: ["app/src/main/java/com/lilyan/geotpeu/ui/LoginScreen.kt","app/src/main/java/com/lilyan/geotpeu/widget/ChargeWidget.kt"]
---

# Surface brief: Dashboard (vehicle home)

Scope: the app's main screen (DashboardScreen), plus the login screen, app icon and Glance widget in the same world.
Mode: Operate. Platform: Android (Compose, Material 3, Material You dynamic color, system light/dark).
Audience/job: see PRODUCT.md. Read charge, range, charging end, freshness, lock/openings in one glance; reach commands with the thumb.
Constraints: no grid of identical cards; must not look like an official brand app; vehicle name and picture come from the API; demo data only in screenshots.
Open decisions: remote commands stay disabled until MQTT lands (honest disabled state with reason).

## Direction contract

THESIS: The car itself is the home screen. The category default buries the car in a header and stacks tiles; here the official render of the user's exact car owns the upper screen on a calm studio ground, and everything else lives in one Material bottom sheet that peeks with the essentials and expands for detail.

OWN-WORLD: Online configurator / showroom studio, translated into Material You: ground is the dynamic surfaceContainer tone (studio wall), the car sits on a soft elliptical floor shadow, the sheet is the plain surface tone with a 28dp top radius and drag handle. One accent (dynamic primary) for charge fill, active command and charging state; error role only for unlocked/open/failure. Roboto Flex on the whole Material type scale (downloadable Google Font, system Roboto fallback), light weight only for the big percentage, tabular figures for numbers. Round 56dp tonal command buttons.

STORY: The user opens the app and sees their car and its charge instantly from cache, with how old it is. They read %, range and charging end in the peeking sheet, tap a command with the thumb, or pull the sheet up for locks, openings, climate, 12 V, SoH, temperature, mileage, position. Errors appear as a banner with Retry; nothing loads forever.

FIRST VIEWPORT: Top: vehicle name (from API) large, brand and data age below, refresh state. Middle ~45% height: car render edge to edge with floor shadow. Bottom sheet peeking ~44%: 72sp light % left and range right, thin charge track, charging status line in primary with end time and rate, row of four round commands (Clim, Charge, Verrouiller, Plus), alert line for unlocked/open in error color. Signature move: the sheet expanding shrinks and lifts the car (it stays visible, scaled down) so the car never leaves the screen.

FORM: grounded candidate "Voiture plein écran", safer-register round 3 (user-requested, assigned index suspended), seed:4ae84bdf2133d52f.

FINISH: "unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance"
