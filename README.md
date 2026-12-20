# GpPilot

GpPilot is a desktop RuneLite side panel for informational Grand Exchange data:

- **Flips** — browse potential margins, profit, ROI, volume, limits, and market signals.
- **High Alch** — compare alchemy cost, per-cast profit, ROI, hourly estimate, and nature rune assumptions.
- **Flux** — review recent price movement, volume spikes, dump/pump signals, and the nested **Plan** tab for public arbitrage opportunities.
- **Plan** — browse public time-arbitrage opportunities and optionally activate a manual Pilot for a selected plan.
- **Slots** — compare your locally read GE offers with public prices (opt-in).
- **Alerts** — optionally poll for flip, alch, dump, and pump alerts and show desktop/chat notifications.

## Data source and privacy

Market data comes from the RuneScape Wiki through the GpPilot public API at `https://gppilot.lovable.app`. Requests contain selected filters, item IDs, or alert criteria; the Plan tab fetches the same public opportunity feed for everyone and does not upload the selected plan. GpPilot does not transmit a player's RSN, account hash, bank, or location. Requests to the third-party API reveal the requester's IP address; auto-refresh, alert polling, and the slot tracker are opt-in.

**Informational only. GpPilot never submits, buys, sells, or cancels an offer.** When GE slot tracking is enabled, the configurable GE entry hotkey (default `E`) fills the current market quote in an already-open GE price prompt, or the 4-hour buy limit in a buy quantity prompt; you must review and confirm the offer yourself. Right-clicking a result queues it as a clickable suggestion for in-game GE item-search screens. The most recently selected item remains queued until you right-click another item or disable the plugin. Open a GE item search and click the GpPilot item row to select it; GpPilot does not trigger the selection or submit an offer. Volume represents observed trading and does not guarantee a fill. Flip `netProfit` already accounts for GE tax; the plugin does not subtract tax a second time. High alchemy has no GE tax.

The Plan tab loads public historical time-arbitrage opportunities when opened. It shows when the source prices were updated, available model confidence/training details and historical outcomes, and warns when the feed marks data stale or a cached snapshot is being shown. Its feed is cached locally for 15 minutes; repeated retries use exponential backoff and respect the server's `Retry-After` header. Fractional average-price estimates are shown alongside the whole-GP value Pilot can enter. Matching plans also add estimated buy and sell times to the GE setup info box after the Plan feed has loaded; this does not require Pilot to be active. While Pilot is active, pressing `E` in an open GE price prompt for that plan's item fills its expected buy or sell price; it does not fill or submit an offer automatically. Pilot prices remain estimates, not guaranteed fills or earnings.

## GE slot tracker

The Slots tab reads your own offers from RuneLite locally and compares them with public market prices. When the tracker is enabled, occupied GE slots also receive a subtle status-colored outline clipped to the GE window: green for competitive, red for outbid/undercut, amber for overpaying/underpriced, and blue for completed. Unknown or low-activity offers use the existing BUY/SELL colors when market status is unavailable. Hovering an offer shows its status and market details in a larger panel positioned outside the GE window; when there is no clear space, the panel stays hidden rather than covering the GE. It stays on the last selected offer when you click into its details, updates when you hover another offer, and clears when the GE closes or tracking is disabled. It also previews market data in the BUY and SELL setup screens after an item is selected, before the offer is submitted. Liquidity is shown as 5-minute and 24-hour observed volume only, not as order-book depth or a guaranteed fill. Sell offers show the estimated GE tax after tax rules are applied.

The tracker and its notifications can be configured independently. The tracker and AI recommendations are **off by default** because each request to the third-party API reveals your IP address. When enabled, price lookups send only item IDs, while AI recommendations send only the selected item ID and BUY/SELL action; offer prices, quantities, account details, and player information are never sent. Enable both GE slot tracking and AI recommendations to show the action-specific signal after the existing market details. Requests are canceled or discarded when the selected item/action changes. Recommendations are informational only; fills and earnings are not guaranteed. The tracker does not submit or change GE offers.

GpPilot also keeps a local weighted-average cost basis from buy fills it observes, saves it to the active RuneLite profile, and reduces it as sell fills complete. The GE preview estimates profit after tax using your entered buy/sell price and this tracked basis. Items bought before GpPilot observed their offer, or outside the GE, have an unknown cost basis and are not assigned a guessed profit. These estimates are informational and do not guarantee a sale or fill.

The tracker requires the public `/api/public/prices` endpoint described in the build guide's website-repository E1 step. The Plan tab uses the public `/api/public/time-arbitrage` endpoint. Enabling AI recommendations additionally requires `/api/public/recommendation`. Alert and panel polling remain independently opt-in.

## Settings

**General** controls an optional cash budget, membership, flip risk profile, and panel refresh interval.

**Alerts** is opt-in and controls the alert interval, alert types, maximum notifications per poll, and per-item cooldown. Alert thresholds use zero to mean “off”; minimum confidence defaults to 40. Item ID filters accept up to 200 positive IDs. Invalid IDs are omitted from requests.

**Delivery** independently controls RuneLite desktop notifications, chat messages, logged-in-only polling, and the unseen tab badge. Chat messages are off by default to avoid filling the game chatbox; desktop notifications remain enabled by default. Alert history is held in memory and clears when the plugin stops.

The RuneLite third-party-server warning is shown beside panel refresh, alert polling, the slot tracker, and AI recommendations settings.

## Development

The project targets Java 11 and uses the RuneLite client libraries already provided by the official example-plugin template. Run `./gradlew build` to compile and test. To launch the development client, run `./gradlew run`; sign in using RuneLite's [Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts) instructions.
