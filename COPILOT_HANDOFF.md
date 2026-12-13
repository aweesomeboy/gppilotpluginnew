# Copilot handoff: GpPilot

## User request

Build the Java 11 RuneLite plugin GpPilot from the supplied build guide and visual mockups. The user asked for a GitHub pull request and wants later Copilot work recorded here. Match the mockups closely, but follow the guide's exact values when they differ.

## Current state

- Repository: `aweesomeboy/gppilotpluginnew`
- Branch: `xxaw3xx3-alt-gppilot-plugin`
- Existing draft PR: [#1](https://github.com/aweesomeboy/gppilotpluginnew/pull/1), based on `master`
- The PR was last confirmed at `1269ddc` (`Keep result list visible below panel toolbar`) before the latest UI correction.
- The plugin, API client, tabs/cards, alerts, opt-in GE slot tracker, README, and focused tests are implemented.
- The user reported the panel still looked empty and sent a RuneLite screenshot. RuneLite starts and GpPilot loads, but the Flips/Alch/Flux filter toolbar was vertically misplaced and result cards were not visible.

## UI diagnosis and current uncommitted fix

The first attempt capped `GpPilotPanel.toolbarSlot` at its preferred height, but that did not fix the screenshot. A focused regression test measured the collapsed `FilterBar` preferred height at 2636 px: its hidden advanced-filter drawer remained inside a `GridLayout`, inflating the preferred height and stretching the visible rows.

`FilterBar` now uses a vertical `BoxLayout`, constrains the visible toolbar rows to their preferred heights, and adds/removes the advanced drawer only when the Filters button is toggled. `FilterBarLayoutTest` checks that the collapsed toolbar stays compact and expanding filters increases its height. The focused test and clean build pass.

## Important files

- `src/main/java/com/gppilot/ui/GpPilotPanel.java`: panel header, KPI strip, tabs, toolbar slot, tab pages.
- `src/main/java/com/gppilot/ui/FilterBar.java`: search, category chips, sort, and expandable advanced filters; contains the current correction.
- `src/main/java/com/gppilot/ui/ResultList.java`: result cards and loading/empty/error states.
- `src/main/java/com/gppilot/slots/SlotTrackerService.java`: opt-in, read-only GE slot tracking.
- `src/test/java/com/gppilot/ui/FilterBarLayoutTest.java`: collapsed/expanded toolbar sizing regression test.

## Remaining work

1. Push the verified FilterBar correction and this handoff file to the existing branch/PR; do not create another PR.
2. Relaunch with `./gradlew run` and ask the user to confirm the toolbar is at the top and result cards are visible. Do not automate game input; only the user can validate in-game behavior.
3. The user previously observed `/api/public/prices` returning 404; live GE slot price checks remain dependent on that website endpoint.

The development environment runs Java 17, while the plugin targets Java 11. RuneLite logged a reflective-access warning during startup but GpPilot still started. It also used a generated fallback when the plugin icon resource was unavailable.
