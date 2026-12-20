package com.gppilot;

import java.awt.event.KeyEvent;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Keybind;
import net.runelite.client.config.Notification;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup("gppilot")
public interface GpPilotConfig extends Config
{
	String GENERAL = "general";
	String ALERTS = "alerts";
	String THRESHOLDS = "thresholds";
	String ALERT_ITEMS = "alertItems";
	String DELIVERY = "delivery";
	String SLOTS = "slots";
	String SLOT_NOTIFICATIONS = "slotNotifications";

	@ConfigSection(name = "General", description = "General panel settings", position = 0)
	String generalSection = GENERAL;
	@ConfigSection(name = "Alerts", description = "Alert polling and alert types", position = 1)
	String alertsSection = ALERTS;
	@ConfigSection(name = "GE slot tracker", description = "Read-only Grand Exchange offer tracking", position = 2)
	String slotsSection = SLOTS;
	@ConfigSection(name = "GE slot notifications", description = "Notifications for slot status transitions", position = 3, closedByDefault = false)
	String slotNotificationsSection = SLOT_NOTIFICATIONS;
	@ConfigSection(name = "Alert thresholds", description = "Optional alert filters; zero disables a threshold", position = 4)
	String thresholdsSection = THRESHOLDS;
	@ConfigSection(name = "Alert items", description = "Optional item ID and name filters", position = 5)
	String alertItemsSection = ALERT_ITEMS;
	@ConfigSection(name = "Delivery", description = "How alerts are delivered", position = 6)
	String deliverySection = DELIVERY;

	enum Membership
	{
		ALL, P2P, F2P
	}

	enum RiskProfile
	{
		CONSERVATIVE, BALANCED, AGGRESSIVE
	}

	@ConfigItem(keyName = "slotTrackerEnabled", name = "Enable GE slot tracker", description = "Read your own offers locally and compare item IDs with GpPilot prices", section = SLOTS,
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers")
	default boolean slotTrackerEnabled() { return false; }

	@ConfigItem(keyName = "slotAiRecommendationsEnabled", name = "AI buy/sell recommendations", description = "Show an informational item- and action-specific AI signal in the GE info box", section = SLOTS,
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers")
	default boolean slotAiRecommendationsEnabled() { return false; }

	@Range(min = 60, max = 600)
	@ConfigItem(keyName = "slotCheckSeconds", name = "Price check interval", description = "How often active offers are compared with market prices", section = SLOTS)
	@Units("seconds")
	default int slotCheckSeconds() { return 60; }

	@Range(min = 0, max = 5)
	@ConfigItem(keyName = "slotTolerancePercent", name = "Competitive tolerance", description = "Price difference accepted as competitive", section = SLOTS)
	@Units("%")
	default double slotTolerancePercent() { return 0.5; }

	@Range(min = 5, max = 240)
	@ConfigItem(keyName = "slotStaleMinutes", name = "Stale price threshold", description = "Show low activity after this many minutes without a trade", section = SLOTS)
	@Units("minutes")
	default int slotStaleMinutes() { return 30; }

	@Range(min = 0, max = 50)
	@ConfigItem(keyName = "slotMoveThresholdPercent", name = "Market move threshold", description = "Warn when market prices move by at least this percentage", section = SLOTS)
	@Units("%")
	default double slotMoveThresholdPercent() { return 3.0; }

	@Range(min = 0, max = 1_000_000)
	@ConfigItem(keyName = "slotMoveMinGp", name = "Minimum market move", description = "Ignore market movements smaller than this amount", section = SLOTS)
	@Units("gp")
	default int slotMoveMinGp() { return 5; }

	@ConfigItem(keyName = "slotShowBadge", name = "Show attention badge", description = "Show the count of slots that need attention", section = SLOTS)
	default boolean slotShowBadge() { return true; }

	@ConfigItem(keyName = "slotPriceHotkey", name = "GE entry hotkey", description = "In a GE price prompt, fill the active plan price or current market quote; in a buy quantity prompt, fill the 4-hour buy limit", section = SLOTS)
	default Keybind slotPriceHotkey() { return new Keybind(KeyEvent.VK_E, 0); }

	@ConfigItem(keyName = "slotNotificationsEnabled", name = "Enable slot notifications", description = "Master switch for all GE slot notifications", section = SLOT_NOTIFICATIONS)
	default boolean slotNotificationsEnabled() { return true; }

	@ConfigItem(keyName = "slotNotifyOutbid", name = "Outbid / undercut", description = "Notify when a buy is outbid or a sell is undercut", section = SLOT_NOTIFICATIONS)
	default Notification slotNotifyOutbid() { return Notification.ON; }

	@ConfigItem(keyName = "slotNotifyMoved", name = "Market moved", description = "Notify when market prices cross the move threshold", section = SLOT_NOTIFICATIONS)
	default Notification slotNotifyMoved() { return Notification.ON; }

	@ConfigItem(keyName = "slotNotifyOverpaying", name = "Overpaying / underpriced", description = "Notify when a buy is overpaying or a sell is underpriced", section = SLOT_NOTIFICATIONS)
	default Notification slotNotifyOverpaying() { return Notification.OFF; }

	@ConfigItem(keyName = "slotNotifyComplete", name = "Offer completed", description = "Notify when an offer completes", section = SLOT_NOTIFICATIONS)
	default Notification slotNotifyComplete() { return Notification.OFF; }

	@ConfigItem(keyName = "slotChatMessage", name = "Game chat message", description = "Also post slot status notifications in the game chatbox", section = SLOT_NOTIFICATIONS)
	default boolean slotChatMessage() { return true; }

	@Range(min = 1, max = 120)
	@ConfigItem(keyName = "slotNotifyCooldownMinutes", name = "Notification cooldown", description = "Minimum time between notifications for one slot", section = SLOT_NOTIFICATIONS)
	@Units("minutes")
	default int slotNotifyCooldownMinutes() { return 10; }

	@ConfigItem(keyName = "slotOnlyWhenUnfocused", name = "Only when RuneLite is unfocused", description = "Deliver slot notifications only when RuneLite does not have focus", section = SLOT_NOTIFICATIONS)
	default boolean slotOnlyWhenUnfocused() { return false; }

	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "cashStack", name = "Cash stack", description = "Optional cash budget used to estimate total profit", section = GENERAL)
	@Units("gp")
	default int cashStack() { return 0; }

	@ConfigItem(keyName = "membership", name = "Membership", description = "Membership filter shared by all tabs", section = GENERAL)
	default Membership membership() { return Membership.ALL; }

	@ConfigItem(keyName = "riskProfile", name = "Risk profile", description = "Preferred risk profile for flips", section = GENERAL)
	default RiskProfile riskProfile() { return RiskProfile.BALANCED; }

	@ConfigItem(keyName = "autoRefresh", name = "Auto-refresh panel", description = "Automatically refresh the visible tab", section = GENERAL,
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers")
	default boolean autoRefresh() { return false; }

	@Range(min = 1, max = 30)
	@ConfigItem(keyName = "refreshMinutes", name = "Refresh interval", description = "Panel refresh interval in minutes", section = GENERAL)
	@Units("minutes")
	default int refreshMinutes() { return 2; }

	@ConfigItem(keyName = "enableAlerts", name = "Enable alerts", description = "Poll GpPilot's public API for informational alerts", section = ALERTS,
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers")
	default boolean enableAlerts() { return false; }

	@ConfigItem(keyName = "manualAssistAutopilot", name = "Autopilot (manual assist)", description = "Poll alerts every 10 seconds and queue the top new recommendation as a GE search suggestion. You perform all GE actions.", section = ALERTS,
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers")
	default boolean manualAssistAutopilot() { return false; }

	@Range(min = 1, max = 30)
	@ConfigItem(keyName = "alertInterval", name = "Check every", description = "Minimum alert polling interval", section = ALERTS)
	@Units("minutes")
	default int alertInterval() { return 2; }

	@ConfigItem(keyName = "alertFlips", name = "Flips", description = "Include flip alerts", section = ALERTS)
	default boolean alertFlips() { return true; }
	@ConfigItem(keyName = "alertAlch", name = "High alch", description = "Include high alch alerts", section = ALERTS)
	default boolean alertAlch() { return false; }
	@ConfigItem(keyName = "alertDumps", name = "Dumps", description = "Include dump signals", section = ALERTS)
	default boolean alertDumps() { return true; }
	@ConfigItem(keyName = "alertPumps", name = "Pumps", description = "Include pump signals", section = ALERTS)
	default boolean alertPumps() { return false; }

	@Range(min = 1, max = 10)
	@ConfigItem(keyName = "maxAlertsPerCheck", name = "Max alerts per check", description = "Maximum new alerts delivered at once", section = ALERTS)
	default int maxAlertsPerCheck() { return 3; }
	@Range(min = 5, max = 240)
	@ConfigItem(keyName = "alertCooldown", name = "Item cooldown", description = "Minutes before the same item may alert again", section = ALERTS)
	@Units("minutes")
	default int alertCooldown() { return 30; }

	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "minProfit", name = "Minimum profit per item", description = "Zero disables this threshold", section = THRESHOLDS)
	@Units("gp")
	default int minProfit() { return 0; }
	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "minBudgetedProfit", name = "Minimum budgeted profit", description = "Zero disables this threshold", section = THRESHOLDS)
	@Units("gp")
	default int minBudgetedProfit() { return 0; }
	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "minRoi", name = "Minimum ROI", description = "Zero disables this threshold", section = THRESHOLDS)
	@Units("%")
	default double minRoi() { return 0; }
	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "maxRoi", name = "Maximum ROI", description = "Zero disables this threshold", section = THRESHOLDS)
	@Units("%")
	default double maxRoi() { return 0; }
	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "minVolume", name = "Minimum daily volume", description = "Zero disables this threshold", section = THRESHOLDS)
	@Units("items")
	default int minVolume() { return 0; }
	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "maxVolume", name = "Maximum daily volume", description = "Zero disables this threshold", section = THRESHOLDS)
	@Units("items")
	default int maxVolume() { return 0; }
	@Range(min = 0, max = 100)
	@ConfigItem(keyName = "minConfidence", name = "Minimum confidence", description = "Minimum confidence score (0 disables this threshold)", section = THRESHOLDS)
	@Units("%")
	default int minConfidence() { return 40; }
	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "minLimit", name = "Minimum buy limit", description = "Zero disables this threshold", section = THRESHOLDS)
	@Units("items")
	default int minLimit() { return 0; }
	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "minPrice", name = "Minimum item price", description = "Zero disables this threshold", section = THRESHOLDS)
	@Units("gp")
	default int minPrice() { return 0; }
	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "maxPrice", name = "Maximum item price", description = "Zero disables this threshold", section = THRESHOLDS)
	@Units("gp")
	default int maxPrice() { return 0; }
	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "minSpike", name = "Minimum volume spike", description = "Minimum dump/pump volume spike; zero disables this threshold", section = THRESHOLDS)
	@Units("x")
	default double minSpike() { return 0; }
	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "minChange", name = "Minimum price change", description = "Zero disables this threshold", section = THRESHOLDS)
	@Units("%")
	default double minChange() { return 0; }
	@Range(min = 0, max = Integer.MAX_VALUE)
	@ConfigItem(keyName = "maxChange", name = "Maximum price change", description = "Zero disables this threshold", section = THRESHOLDS)
	@Units("%")
	default double maxChange() { return 0; }

	@ConfigItem(keyName = "includeItemIds", name = "Only these item IDs", description = "Comma-separated positive item IDs; at most 200", section = ALERT_ITEMS)
	default String includeItemIds() { return ""; }
	@ConfigItem(keyName = "excludeItemIds", name = "Never these item IDs", description = "Comma-separated positive item IDs; at most 200", section = ALERT_ITEMS)
	default String excludeItemIds() { return ""; }
	@ConfigItem(keyName = "alertNameSearch", name = "Name search", description = "Optional item name search", section = ALERT_ITEMS)
	default String alertNameSearch() { return ""; }

	@ConfigItem(keyName = "desktopNotifications", name = "Desktop notifications", description = "Show RuneLite desktop notifications", section = DELIVERY)
	default boolean desktopNotifications() { return true; }
	@ConfigItem(keyName = "chatMessages", name = "Game chat messages", description = "Print alerts in the game chatbox", section = DELIVERY)
	default boolean chatMessages() { return false; }
	@ConfigItem(keyName = "onlyLoggedIn", name = "Only while logged in", description = "Skip polling while not logged in", section = DELIVERY)
	default boolean onlyLoggedIn() { return true; }
	@ConfigItem(keyName = "showUnseenBadge", name = "Show unseen badge", description = "Show a badge for unseen alerts", section = DELIVERY)
	default boolean showUnseenBadge() { return true; }

	@ConfigItem(keyName = "lastTab", name = "Last selected tab", description = "Remember the last selected panel tab", hidden = true)
	default String lastTab() { return "Flips"; }
}
