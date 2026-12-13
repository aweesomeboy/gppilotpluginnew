# Copilot README: GpPilot

This document is the engineering handoff and work log for future Copilot sessions. It complements the user-facing `README.md`; it is not a transcript.

## Project at a glance

GpPilot is a Java 11 RuneLite side-panel plugin for informational Grand Exchange data. It does not automate gameplay or send player/account data to the public API.

The source is already organized by responsibility; avoid unnecessary package moves:

```text
src/main/java/com/gppilot/
  GpPilotPlugin.java, GpPilotConfig.java
  alerts/     alert polling and de-duplication
  api/        HTTP client, response/error types, DTOs
  slots/      local GE snapshots, evaluation, transitions, reference prices
  ui/         panel, tabs, filter bar, cards, banners, theme
  util/       formatting and debouncing
src/test/java/com/gppilot/
  api/, alerts/, slots/, ui/, util/
src/test/resources/
  API response fixtures and test logging configuration
```

`build.gradle`, `settings.gradle`, `runelite-plugin.properties`, `LICENSE`, and the user-facing `README.md` remain at the repository root. There are no leftover `com.example` source classes in the current tree.

## Implemented features

- Flips, high-alchemy, and price-flux tabs with filtering, sorting, paging, result cards, loading/empty/error states, and KPI summaries.
- Async API client with DTOs, error handling, request cancellation/sequencing, and public price lookup support.
- Opt-in alert polling, in-memory history, de-duplication, and configured notification delivery.
- Opt-in, read-only GE Slots tracker. Offers are read locally; public price requests contain item IDs only. No account data, offer values, quantities, or player information are sent.
- Plugin configuration, privacy warnings for third-party requests, user-facing setup/privacy documentation, and focused unit tests.

## Work log and fixes

1. Replaced the RuneLite example template with GpPilot and implemented the API, UI, alerts, slots tracker, tests, and documentation from the supplied build guide.
2. Fixed a card-render startup `NullPointerException` by setting the card DTO before rendering.
3. Fixed initial filter selection firing a fetch before the tab state was registered.
4. The first toolbar sizing cap did not resolve the user's screenshot. A regression test measured a collapsed filter-bar preferred height of 2,636 px: the hidden advanced drawer remained in a `GridLayout` and inflated the toolbar.
5. Reworked the filter rows as a compact vertical stack, constrained visible row heights, and add/remove the advanced drawer only when expanded. `FilterBarLayoutTest` guards collapsed and expanded sizing.
6. User visually retested the latest RuneLite build and confirmed that result cards appeared below the filters.
7. Pull request #1 merged the complete plugin, #2 merged the filter layout fix, #3 merged the documentation cleanup, and #4 merged the expanded-card height fix. All merged on 2026-12-13.
8. Organized this Copilot-specific project history in `COPILOT_README.md`, removed the obsolete handoff file and the empty screenshot placeholder, and confirmed that the Java source packages are already grouped by responsibility.
9. A later screenshot showed expanded Flux card details overlapping. `ResultCard` now derives expanded card height from the actual detail content and keeps the expanded minimum height in sync. `ResultCardTest` covers a full Flux detail set.
10. The next screenshot showed expanded price values outside the narrow side panel. `ResultCard` had an `Integer.MAX_VALUE` preferred width, which pushed the right-hand value column off-screen. Its preferred width now defers to the viewport while its maximum width still permits stretching; a regression test checks visible price bounds at panel width.
11. The user visually confirmed the expanded price values are visible after the preferred-width correction.

## Validation and environment notes

- `./gradlew clean build` passed after the filter layout correction.
- `./gradlew run` launched RuneLite and logged `GpPilot started`.
- The host runs Java 17 while the project targets Java 11. RuneLite logged a reflective-access warning, but GpPilot started.
- The plugin icon resource was unavailable at runtime and RuneLite used the generated fallback icon.
- The public `/api/public/flips?limit=1` endpoint returned HTTP 200 during investigation.
- The public `/api/public/prices?ids=536,4151` endpoint returned HTTP 404 during investigation. The Slots tracker needs the website repository's E1 endpoint deployed before live market-price behavior can be validated.

## Development and safety

Run `./gradlew test` for tests, `./gradlew clean build` for a clean verification, and `./gradlew run` for the development client. Follow RuneLite's [Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts) guide to sign in.

Read `AGENTS.md` before changing plugin code. Keep Java 11 compatibility, use RuneLite gameval constants, use OkHttp asynchronously for network requests, keep disk/network I/O off the client thread, and preserve config-key compatibility. Never automate game input or interact with the live game on the user's behalf. The user must verify in-game behavior.
