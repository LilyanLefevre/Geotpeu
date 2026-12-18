---
name: Geotpeu
description: An unofficial Stellantis EV client where the car is the home screen and everything else lives in one Material sheet.
colors:
  steel-blue: "#2F5E9E"
  steel-blue-container: "#D6E3FF"
  on-steel-blue-container: "#001B3E"
  studio-wall: "#EDEDF4"
  studio-floor: "#E2E2E9"
  sheet-surface: "#F9F9FF"
  command-tonal: "#E7E8EE"
  ink: "#191C20"
  muted-ink: "#44474E"
  hairline: "#C4C6D0"
  slate-body: "#555F71"
  stale-mauve: "#6E5676"
  alert-red: "#BA1A1A"
  alert-container: "#FFDAD6"
  on-alert-container: "#410002"
  night-steel-blue: "#A8C8FF"
  night-studio-wall: "#1D2024"
  night-sheet: "#282A2F"
  night-ink: "#E2E2E9"
  night-muted-ink: "#C4C6D0"
  night-stale-mauve: "#DABDE2"
  night-alert-red: "#FFB4AB"
typography:
  display:
    fontFamily: "Roboto Flex, Roboto, sans-serif"
    fontSize: "72sp"
    fontWeight: 300
    lineHeight: "76sp"
    letterSpacing: "-1.5sp"
    fontFeature: "tnum"
  headline-medium:
    fontFamily: "Roboto Flex, Roboto, sans-serif"
    fontSize: "28sp"
    fontWeight: 400
    lineHeight: "36sp"
  headline-small:
    fontFamily: "Roboto Flex, Roboto, sans-serif"
    fontSize: "24sp"
    fontWeight: 400
    lineHeight: "32sp"
  title-large:
    fontFamily: "Roboto Flex, Roboto, sans-serif"
    fontSize: "22sp"
    fontWeight: 400
    lineHeight: "28sp"
    fontFeature: "tnum"
  title-medium:
    fontFamily: "Roboto Flex, Roboto, sans-serif"
    fontSize: "16sp"
    fontWeight: 500
    lineHeight: "24sp"
    letterSpacing: "0.15sp"
  title-small:
    fontFamily: "Roboto Flex, Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
    letterSpacing: "0.1sp"
  body-large:
    fontFamily: "Roboto Flex, Roboto, sans-serif"
    fontSize: "16sp"
    fontWeight: 400
    lineHeight: "24sp"
    letterSpacing: "0.5sp"
  body-medium:
    fontFamily: "Roboto Flex, Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "20sp"
    letterSpacing: "0.25sp"
  body-small:
    fontFamily: "Roboto Flex, Roboto, sans-serif"
    fontSize: "12sp"
    fontWeight: 400
    lineHeight: "16sp"
    letterSpacing: "0.4sp"
    fontFeature: "tnum"
  label-medium:
    fontFamily: "Roboto Flex, Roboto, sans-serif"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: "16sp"
    letterSpacing: "0.5sp"
rounded:
  row: "12dp"
  banner: "16dp"
  widget: "24dp"
  sheet: "28dp"
  full: "50%"
spacing:
  xs: "4dp"
  sm: "8dp"
  md: "12dp"
  lg: "16dp"
  xl: "20dp"
  gutter: "24dp"
components:
  bottom-sheet:
    backgroundColor: "{colors.sheet-surface}"
    rounded: "{rounded.sheet}"
    padding: "0 24dp 20dp"
  command-button:
    backgroundColor: "{colors.command-tonal}"
    textColor: "{colors.ink}"
    rounded: "{rounded.full}"
    size: "56dp"
  command-button-active:
    backgroundColor: "{colors.steel-blue}"
    textColor: "#FFFFFF"
    rounded: "{rounded.full}"
    size: "56dp"
  charge-track:
    backgroundColor: "{colors.studio-floor}"
    rounded: "{rounded.full}"
    height: "8dp"
  error-banner:
    backgroundColor: "{colors.alert-container}"
    textColor: "{colors.on-alert-container}"
    rounded: "{rounded.banner}"
    padding: "4dp 4dp 4dp 16dp"
  button-primary:
    backgroundColor: "{colors.steel-blue}"
    textColor: "#FFFFFF"
    rounded: "{rounded.full}"
    height: "52dp"
  login-step-badge:
    backgroundColor: "{colors.steel-blue-container}"
    textColor: "{colors.on-steel-blue-container}"
    rounded: "{rounded.full}"
    size: "28dp"
  widget-card:
    rounded: "{rounded.widget}"
    padding: "8dp 16dp"
---

# Design System: Geotpeu

The binding design contract is [`docs/design-direction.md`](docs/design-direction.md); product truth is [`PRODUCT.md`](PRODUCT.md). This file records the system **as built** in `app/src/main/java/com/lilyan/geotpeu/ui/Theme.kt`, `DashboardScreen.kt`, `CarStage.kt`, `LoginScreen.kt` and `widget/ChargeWidget.kt`. Where they disagree, the contract decides intent and this file must be regenerated from the code after the fix.

Colour tokens above are the **static fallback scheme** (Android 8 to 11). On Android 12+ every colour comes from Material You dynamic colour (`dynamicLightColorScheme` / `dynamicDarkColorScheme`); code must reference **Material roles** (`primary`, `surfaceContainer`, `error`…), never these hex values. Units are Android `dp` and `sp`.

## Overview

**Creative North Star: "The Showroom Studio"**

The car itself is the home screen. The official render of the user's exact car stands on a calm studio ground, as in an online configurator, with a soft elliptical floor shadow under its wheels. Everything else (charge, range, charging state, commands, locks, details) lives in a single Material bottom sheet that peeks with the essentials and expands for the rest. Expanding the sheet shrinks the car rather than covering it: the stage always fills exactly the space between the header and the sheet top, and the sheet is capped at 78 % of the screen height.

The world is stock Material 3 used with restraint: Roboto Flex on the Material type scale, standard components, tonal surfaces. Its character comes from composition and from colour discipline, not from custom chrome. Calm, factual, glanceable: the charge reads in one second, and the age of the data is always on screen.

Confirmed rejections: a header-plus-tile-grid dashboard, anything imitating an official brand app or logo, decorative colour, fake success states.

**Key Characteristics:**
- The car render owns the upper screen on the `surfaceContainer` studio wall, fading to a darker floor.
- One sheet, one list: each value appears once; no grid of identical cards.
- One accent (`primary`) with fixed jobs; `tertiary` for stale data; `error` for alerts only.
- A single light-weight 72 sp number is the only typographic flourish.
- Round 56 dp tonal command buttons with labels underneath.

## Colors

Neutral tonal surfaces carry the world; colour appears only where it means something.

### Primary
- **Steel Blue** (fallback `#2F5E9E`, dynamic `primary`): the charge fill, the charging status line, the active command button, the filled login button, the import success tick. Also the launcher icon background.
- **Steel Blue Container** (`#D6E3FF`, `primaryContainer`): the numbered step badges on the login sheet only.

### Tertiary
- **Stale Mauve** (`#6E5676` / dark `#DABDE2`, `tertiary`): the header age line and its clock icon when the car reported more than 1 h ago. Nothing else.

### Error
- **Alert Red** (`#BA1A1A` / dark `#FFB4AB`, `error`): unlocked or open car (lock line, with icon and medium weight), charging failure, charge track at 15 % or less when not charging, the silhouette tail-light tint.
- **Alert Container** (`#FFDAD6`, `errorContainer`): the error banner ground.

### Neutral
- **Studio Wall** (`#EDEDF4`, `surfaceContainer`): the screen ground behind the car (dashboard and login).
- **Studio Floor** (`#E2E2E9`, `surfaceContainerHighest`): the gradient floor under the car (transparent at 55 % of the stage height to 70 % alpha at the bottom) and the charge track.
- **Sheet Surface** (`#F9F9FF`, `surface`): the sheet in light mode. In dark mode the sheet uses `surfaceContainerHigh` (`#282A2F`) so it reads as lifted above the wall; this switch is the `ColorScheme.sheet` extension.
- **Command Tonal** (`#E7E8EE`, `surfaceContainerHigh` in light; `surfaceContainerHighest` `#33353A` in dark): inactive command button containers, always one step above the sheet.
- **Ink / Muted Ink** (`onSurface` / `onSurfaceVariant`): values and headings / secondary labels, units, the brand-and-age line, footer stamps.
- **Hairline** (`outlineVariant`): the drag handle and dividers.
- **Slate Body** (`secondary`, dark `outline`): paint of the drawn fallback silhouette.

### Named Rules
**The Jobs Not Decoration Rule.** Every non-neutral pixel answers a state: `primary` means charge or active, `tertiary` means stale, `error` means alert. A colour with no state behind it does not ship.

**The Never Colour Alone Rule.** Every coloured state also carries an icon or a word: the lock icon and "ouvert : coffre", the clock icon beside a stale age, the words "En charge" in the status line.

## Typography

**Font:** Roboto Flex on every role of the Material 3 type scale, downloaded through Google Play services fonts (`ui-text-google-fonts`, nothing bundled in the APK); system Roboto renders until it is available (first launch, offline, no Play services). All sizes in `sp` so type follows the system font size.

### Hierarchy
- **Display** (300, 72/76 sp, -1.5 sp tracking, tabular figures): the charge percentage only. The "%" beside it is `headlineMedium` in muted ink.
- **Headline Medium** (400, 28/36 sp): the percent sign; "Geotpeu" on the login screen.
- **Headline Small** (400, 24/32 sp): the vehicle name in the header, centred, one line.
- **Title Large** (400, 22/28 sp, tabular): the range ("231 km").
- **Title Medium** (500, 16/24 sp): section heading "Détails", login step titles, empty-state titles.
- **Title Small** (500, 14/20 sp): the charging status line.
- **Body Large / Medium** (400, 16/24 and 14/20 sp): list values; supporting lines, banner text, lock line.
- **Body Small** (400, 12/16 sp, tabular): the disabled-commands explanation, footer stamps (18 sp line height there).
- **Label Medium** (500, 12/16 sp): command button labels, up to two lines, centred.

**The One Light Number Rule.** Light weight belongs to the charge percentage alone. Every other figure uses the stock weight of its role.

## Layout

- **Dashboard:** `BottomSheetScaffold` on the studio wall. Header (name, brand and age, 48 dp refresh slot on the right; 64 dp start padding balances it), optional error banner, then the car stage sized to the gap down to the sheet top.
- **Sheet:** 28 dp drag-handle zone; peek height is the measured essentials block plus the handle, capped at 60 % of the screen; expanded content capped at 78 % so at least 22 % of the screen stays car.
- **Car stage:** car width is `min(108 % of width, 86 % of stage height × aspect)`, so it bleeds slightly past the screen edges; anchored a little below centre (vertical bias 0.45).
- **Gutters:** 24 dp horizontal inside the sheet and login sheet; 16 dp around banners; list rows inset 8 dp with Material's own padding.
- **Rhythm:** 4 / 8 / 12 / 16 / 20 / 24 dp. Essentials: 12 dp between number and track, 10 dp track to status, 20 dp to commands, 16 dp to lock line, 20 dp bottom.
- **Large font (font scale ≥ 1.5):** percentage and range stack vertically; commands wrap to two per row at 150 dp wide instead of four at 80 dp.
- **Widget:** responsive layouts at the breakpoints strip 110×48 (and 110×72 with the track), square 110×110, bar 250×48 and large 250×110 dp. In responsive mode Glance hands out the matched breakpoint, not the real size, so a layout change needs its own breakpoint. Two picker entries share them: Charge (2×1) and Voiture (4×2).

## Elevation & Depth

Tonal layering, with exactly two shadows.

**Shadow Vocabulary**
- **Floor shadow:** a radial gradient ellipse (`scrim` at 26 % alpha to transparent), 90 % of the car width and 14 % of its height, under the wheels. It is what makes the car stand rather than float.
- **Sheet shadow:** Material sheet shadow elevation 2 dp.

Everything else is flat: depth comes from `surfaceContainer` (wall) below `surface` / `surfaceContainerHigh` (sheet).

**The Grounded Car Rule.** The car always sits on its floor shadow and floor gradient on the dashboard; the login screen drops the floor (`floor = false`) because the car is a small emblem there.

## Shapes

- **Sheet:** 28 dp top corners (dashboard and login).
- **Round:** command buttons, step badges, the 32×4 dp drag handle, buttons (stock Material full rounding), charge track ends (`StrokeCap.Round`).
- **Banner:** 16 dp for error banners.
- **Row:** 12 dp clip on the tappable position row.
- **Widget:** 24 dp corners.
- **Drawn car:** an original hatchback in profile (400×150 viewBox) with cut-out wheel arches; the launcher icon reuses the same body path in white with a charge bolt over the roof, on Steel Blue, with a monochrome layer for themed icons.

## Components

### Command button (signature)
Character: round, quiet, thumb-sized. A 56 dp circle with a 24 dp outlined icon, label in `labelMedium` 8 dp below, column 80 dp wide. Inactive: `FilledTonalIconButton` on `surfaceContainerHigh` (light) or `surfaceContainerHighest` (dark), one step above the sheet, with `onSurface` icon. Active (clim on, charging): `FilledIconButton` in `primary`. Pending: 22 dp circular progress replaces the icon and the button disables. Disabled: Material disabled tint, label at 60 % alpha, plus one sentence under the row explaining why ("Commandes à distance pas encore disponibles : leur activation par SMS arrive dans une prochaine version."). Four per row: Clim, Charge, lock/unlock, Plus (opens a `DropdownMenu`).

### Charge block
72 sp light percentage left, range right (bottom-aligned), 8 dp track in `primary` on `surfaceContainerHighest`, round caps, no stop indicator, then the status line in `titleSmall` (`primary` when charging, `error` on failure, muted otherwise).

### Lock line
18 dp lock icon plus "Verrouillée · tout est fermé" in muted ink; when unlocked or anything is open it turns `error`, Medium weight, with the open-lock icon.

### Error banner
`errorContainer` surface, 16 dp radius, 20 dp error icon, `bodyMedium` text, "Réessayer" text button only when retrying can help (never during a rate-limit pause).

### Details list
Material `ListItem` rows on `surface`: 24 dp outlined icon in muted ink, label, value right in `bodyLarge`. Introduced by an `outlineVariant` divider and the "Détails" heading. Position is a tappable row that opens a maps app.

### Buttons (login)
Full-width, 52 dp tall: `Button` for the primary action ("Se connecter avec …"), `FilledTonalButton` for reading credentials, `OutlinedButton` for "Valider le code", `TextButton` for secondary toggles. Brand choice is a `SingleChoiceSegmentedButtonRow` with a transparent inactive container. Steps are numbered with 28 dp `primaryContainer` badges beside a `titleMedium` title.

### Widget
Glance card on `widgetBackground`, 24 dp corners, 14 dp side padding.
- **Strip with photo** (2×1, when the car render is available): the transparent render 112 dp wide, right-aligned and vertically centred, with percentage, range and report time stacked on the left over the widget background. The three-quarter-front render puts the nose on the right, so text only overlaps the calmer rear.
- **Strip** (2×1, no photo): percentage at 26 sp with a muted "%", range at 13 sp, the 6 dp charge track when the widget is at least 72 dp tall, then "relevé HH:mm" at 12 sp muted.
- **Square** (2×2): the car render fills the top, then percentage at 28 sp with range, then the report time.
- **Bar** (4×1): the car 96 dp wide on the left; percentage and range on the right, then status and time on one line.
- **Large** (4×2): the car takes half the width; percentage at 40 sp, range, a 6 dp track in `primary` on `surfaceVariant`, status (`primary` when charging), and the report time.

Times are absolute (`Format.stamp`), because the widget is only redrawn on refresh. Without a car picture, the car slot is simply omitted.

### Do:
- **Do** reference Material roles (`primary`, `surfaceContainer`, `error`, `MaterialTheme.colorScheme.sheet`) so dynamic colour works; the hex values here are only the Android 8 to 11 fallback.
- **Do** keep the car on screen in every sheet state: the stage fills the gap to the sheet top and the sheet stops at 78 % of the height.
- **Do** show the data age wherever charge is shown (header, footer, widget), turning it `tertiary` with a clock icon after 1 h.
- **Do** pair every coloured state with an icon or a word.
- **Do** keep touch targets at 48 dp or more, sizes in `sp`, and a `contentDescription` on every control and on the car picture.
- **Do** write UI copy in short, factual French with *tu*.

### Don't:
- **Don't** add a grid of identical cards or repeat a value already shown in the essentials.
- **Don't** use `primary` for decoration or `error` for anything but unlocked, open, failure or critically low charge.
- **Don't** use light weight anywhere except the 72 sp percentage.
- **Don't** use brand logos, official app imagery, or anything that reads as an official Stellantis app.
- **Don't** add a Retry button that would extend a rate-limit pause, or a toast for a command that did nothing.
- **Don't** put real positions, VINs or plates in screenshots; use demo data.

### Top view (commands page)
Original vector car seen from above (viewport 200×420, front up), painted with the body colour sampled from the official render (mean of opaque, saturated pixels) or `secondary`. The glass is near-black with a vertical sheen, and the wheels show at the four corners. State layers: a padlock disc on the roof (`inverseSurface`, shackle animated by a spring; hidden when the lock state is unknown), mirrors that fold when locked, doors rotating 38° and a hatch sliding back when open, airflow waves in the cabin (`#7FC8FF` cool or `#FF9E5E` when it is below 15 °C outside), a charge cable at the rear-left with `primary` dashes flowing while charging, headlight beams (lights command), front ripples (horn), and a `primary` pulse on the part of a pending command. Everything renders still when the system "Remove animations" setting is on.

### Command row (commands page)
Material `ListItem` on a transparent container: leading outlined icon, title, current state as supporting text, and a trailing `FilledTonalButton` with the action verb. The charge limit is a `Switch` plus a 50–100 % `Slider` in steps of 5. Unlock opens a confirmation `AlertDialog`.

### Widget command buttons
Three Glance `CircleIconButton`s (climate, charge, lock) under the essentials in the ≥ 250×140 dp layout: `primary` when the function is active, `secondaryContainer` otherwise. When commands are not activated, they are replaced by "Commandes : à activer dans l'appli" in `primary`, which opens the commands page.

