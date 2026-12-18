# Design direction

This file is the **binding design contract** for Geotpeu's interface. Read it before changing any screen, the widget or the icon, whether you are a contributor or an AI assistant. It sits alongside:

- [`PRODUCT.md`](../PRODUCT.md): who the app is for, what it must do, its principles (product truth);
- [`DESIGN.md`](../DESIGN.md): the design system as built (colour roles, type, spacing, components), derived from the shipped code;
- this file: **why** the screens look the way they do, and what must not drift.

The direction was chosen by the project owner on 2026-12-18. Six candidate directions were presented, then two re-rolls, then a calmer and more familiar round. The owner asked for "more premium, calmer, the car more present" and picked **"Voiture plein écran"** (car full screen).

## The contract

**Thesis.** The car itself is the home screen. The category default buries the car in a header and stacks tiles. Here, the official render of the user's exact car owns the upper screen on a calm studio ground, and everything else lives in one Material bottom sheet that peeks with the essentials and expands for detail.

**Own world.** An online configurator or showroom studio, translated into Material You:

- the ground is the dynamic `surfaceContainer` tone (the studio wall);
- the car sits on a soft elliptical floor shadow;
- the sheet is the plain `surface` tone, with a 28 dp top radius and a drag handle;
- **one accent**, the dynamic `primary`, for the charge fill, the active command and the charging state;
- the `error` role is reserved for alerts: unlocked, open, failure;
- Roboto Flex on the whole Material type scale (downloaded through Google Play services, system Roboto as fallback), with a light weight only for the big percentage and tabular figures for numbers;
- round 56 dp tonal command buttons.

**Story.** The user opens the app and sees their car and its charge instantly, from cache, with how old the data is. They read the charge, range and charging end in the peeking sheet, tap a command with the thumb, or pull the sheet up for locks, openings, climate, 12 V battery, battery health, temperature, mileage and position. Errors appear as a banner with a Retry button. Nothing loads forever.

**First viewport.**

- Top: the vehicle name (from the API) large and centred, with the brand and the data age below it, and the refresh state on the right.
- Middle: the car render, edge to edge, with its floor shadow, sitting just above the sheet.
- Bottom, the sheet peeking with exactly the essentials (about 40 % of the screen, never more than 60 %):
  - 72 sp light percentage on the left, range on the right;
  - thin charge track;
  - charging status line in `primary`, with end time and rate;
  - row of four round commands (Clim, Charge, Verrouiller, Plus);
  - lock and openings line, in `error` with an icon when something is open.

**Signature move.** Expanding the sheet **shrinks the car instead of covering it**: the car stage always fills exactly the space between the header and the top of the sheet, so the car never leaves the screen. The sheet is capped at 78 % of the screen height.

## Rules that follow from it

1. **The car leads.** Its picture is the official render of the exact car, from `/user/vehicles` → `pictures[]`, with the studio background removed on download. When there is no picture, a neutral drawn silhouette in theme colours replaces it. Never use a brand logo or an image imitating an official app.
2. **One sheet, no tile grid.** Details are a Material list, one value per row, each value shown **once** (lock and openings live only in the essentials line). No grid of identical cards.
3. **Colour has jobs, not decoration.** Material You dynamic colour, light and dark from the system. `primary` for charge and active state, `tertiary` for stale data (older than 1 h, with a clock icon), `error` for alerts. State is never carried by colour alone: every alert has an icon or a word.
4. **Freshness is always visible.** The header shows when the car reported ("relevé il y a 2 min"); the footer shows both the car time and the app fetch time; the widget shows the age too.
5. **Honest controls.** Unavailable commands are disabled and say why in one sentence. There is no fake success and no toast for a command that did nothing. During a rate-limit pause the error banner has no Retry button, because retrying would only extend the block.
6. **Material, natively.** Standard Material 3 components (bottom sheet scaffold, filled and tonal icon buttons, segmented buttons, list items, pull-to-refresh), system Back, edge-to-edge insets, 48 dp minimum touch targets, `sp` units, TalkBack labels on every control and on the car picture.
7. **French UI, short and factual**, with informal *tu*: "Stellantis ne répond pas", never "Oups".

## Surfaces in the same world

- **Login:** the same studio ground and the car silhouette at the top, with the steps on a surface sheet: brand (segmented buttons), country, the official app's credentials (read automatically, manual entry folded away), then the brand login.
- **Widgets (Glance):** two entries in the widget picker, "Geotpeu · Charge" (2×1 by default) and "Geotpeu · Voiture" (4×2), one responsive widget with four layouts:
  - **strip**: percentage, range, report time;
  - **square**: car on top, percentage below;
  - **bar**: car left, charge and status right;
  - **large**: car left, percentage, range, track, status and time right.

  The car render appears whenever there is room. Times are absolute ("relevé 13:27"), because a widget is not redrawn every minute.
- **Icon:** an original compact-car silhouette (windows and wheels cut out) with a charge bolt, on steel blue `#2F5E9E`, with a monochrome layer for Android 13+ themed icons.

## The commands page ("Plus")

Same world, second stage. The car is shown **from above**: an original vector drawing, painted with the body colour sampled from the official render. It is the instrument of the commands. Its parts move with the car's state (reported, or expected after a successful command until the car reports again):

- **lock**: the padlock on the roof closes and the mirrors fold; there is no padlock at all when the car doesn't report its lock state;
- **openings**: doors swing open, the hatch slides back;
- **climate**: airflow waves cross the cabin, cool blue or warm orange depending on the outside temperature;
- **charging**: the cable plugs into the rear-left port, and energy dashes flow along it while charging;
- **after a command**: headlights flash for lights and lock; sound ripples come off the front for the horn;
- **pending command**: the part concerned pulses.

All of this freezes into a still image when Android's "Remove animations" setting is on. Below the car, the commands are a Material list, one row per command with its current state and one tonal action button. Unlock always asks for confirmation. Until activation, the top of the list guides the one-time SMS + PIN step.

The **large widget** (4×2 and taller) adds a row of three essential buttons: climate, charge (both toggle with the state) and lock. It never offers unlock.

## Changing the design

- **Small changes** inside this world (a new row, a new state, a fix): follow the rules above, update the screenshot tests if the screen changes, and regenerate [`docs/screenshots`](screenshots) by running the unit tests.
- **A new surface or a different look**: this contract has to be revisited with the owner first. The project uses the *impeccable* design process: product truth in `PRODUCT.md`, a direction chosen by the owner, the build, an independent review, then `DESIGN.md` regenerated from the code. The working brief lives in `.impeccable/surfaces/`.
- Screenshots in the docs always use **demo data**: never a real position, VIN or plate.
