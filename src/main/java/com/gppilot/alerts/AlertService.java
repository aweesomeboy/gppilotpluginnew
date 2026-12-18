package com.gppilot.alerts;

import com.gppilot.GpPilotConfig;
import com.gppilot.api.ApiResult;
import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.AlertItem;
import com.gppilot.api.dto.AlertResponse;
import com.gppilot.util.Format;
import com.gppilot.ui.GpPilotTheme;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.time.LocalDate;
import net.runelite.api.ChatMessageType;
import net.runelite.client.Notifier;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.callback.ClientThread;

public final class AlertService
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AlertService.class);
	private static final long DEFAULT_MIN_POLL_INTERVAL_MILLIS = 60_000L;
	private static final int MANUAL_ASSIST_POLL_INTERVAL_SECONDS = 10;
	private final GpPilotClient api;
	private final GpPilotConfig config;
	private final ScheduledExecutorService executor;
	private final Notifier notifier;
	private final ChatMessageManager chatMessageManager;
	private final ClientThread clientThread;
	private final Supplier<Boolean> loggedIn;
	private final Consumer<List<AlertItem>> onAlerts;
	private final AlertDeduplicator deduplicator = new AlertDeduplicator(System::currentTimeMillis);
	private final List<AlertItem> history = new ArrayList<>();
	private LocalDate today = LocalDate.now();
	private int todayCount;
	private ScheduledFuture<?> schedule;
	private String warning;
	private long lastCheckMillis;
	private long retryAfterAt;
	private boolean requestInFlight;

	public AlertService(GpPilotClient api, GpPilotConfig config, ScheduledExecutorService executor,
		Notifier notifier, ChatMessageManager chatMessageManager, ClientThread clientThread,
		Supplier<Boolean> loggedIn, Consumer<List<AlertItem>> onAlerts)
	{
		this.api = api;
		this.config = config;
		this.executor = executor;
		this.notifier = notifier;
		this.chatMessageManager = chatMessageManager;
		this.clientThread = clientThread;
		this.loggedIn = loggedIn;
		this.onAlerts = onAlerts;
	}

	private void rollDay()
	{
		LocalDate date = LocalDate.now();
		if (!today.equals(date))
		{
			today = date;
			todayCount = 0;
		}
	}

	public synchronized void start()
	{
		reschedule(true);
	}

	public synchronized void reschedule(boolean firstCheck)
	{
		if (schedule != null)
		{
			schedule.cancel(false);
			schedule = null;
		}
		api.cancel(GpPilotClient.Tab.ALERTS);
		retryAfterAt = 0;
		requestInFlight = false;
		warning = null;
		if (!config.enableAlerts() && !config.manualAssistAutopilot())
		{
			return;
		}
		if (!hasTypes())
		{
			warning = "Select at least one alert type to enable polling.";
			return;
		}
		long interval = pollIntervalSeconds(config.manualAssistAutopilot(), config.alertInterval());
		long initialDelay = firstCheck ? 10 : interval;
		schedule = executor.scheduleAtFixedRate(this::checkAlerts, initialDelay, interval, TimeUnit.SECONDS);
	}

	public synchronized void stop()
	{
		if (schedule != null)
		{
			schedule.cancel(true);
			schedule = null;
		}

		api.cancel(GpPilotClient.Tab.ALERTS);
		retryAfterAt = 0;
		requestInFlight = false;
		history.clear();
		todayCount = 0;
		today = LocalDate.now();
	}

	public void checkNow()
	{
		if ((!config.enableAlerts() && !config.manualAssistAutopilot()) || !hasTypes())
		{
			return;
		}
		executor.execute(this::checkAlerts);
	}

	static long pollIntervalSeconds(boolean manualAssistAutopilot, int configuredMinutes)
	{
		return manualAssistAutopilot
			? MANUAL_ASSIST_POLL_INTERVAL_SECONDS
			: Math.max(60, configuredMinutes * 60L);
	}

	static long minimumCheckGapMillis(boolean manualAssistAutopilot)
	{
		return manualAssistAutopilot
			? MANUAL_ASSIST_POLL_INTERVAL_SECONDS * 1000L
			: DEFAULT_MIN_POLL_INTERVAL_MILLIS;
	}

	public synchronized String getWarning()
	{
		if (warning != null)
		{
			return warning;
		}
		return hasInvalidIds(config.includeItemIds()) || hasInvalidIds(config.excludeItemIds())
			? "Some alert item IDs are invalid; only positive unique IDs (maximum 200) are used."
			: null;
	}

	public synchronized List<AlertItem> getHistory()
	{
		return new ArrayList<>(history);
	}

	public synchronized int getTodayCount()
	{
		rollDay();
		return todayCount;
	}

	private void checkAlerts()
	{
		synchronized (this)
		{
			long now = System.currentTimeMillis();
			if (requestInFlight || now < retryAfterAt
				|| now - lastCheckMillis < minimumCheckGapMillis(config.manualAssistAutopilot()))
			{
				return;
			}
			lastCheckMillis = now;
			requestInFlight = true;
		}
		if (config.onlyLoggedIn() && !loggedIn.get())
		{
			finishCheck();
			return;
		}
		try
		{
			Map<String, Object> parameters = buildParameters();
			api.fetchAlerts(parameters, result -> {
				if (result.isStaleCache())
				{
					log.debug("GpPilot alert poll is refreshing an expired cache entry");
					return;
				}

				try
				{
					if (!result.isSuccess())
					{
						if (result.getKind() == ApiResult.Kind.RATE_LIMITED)
						{
							synchronized (this)
							{
								retryAfterAt = Math.max(System.currentTimeMillis()
									+ minimumCheckGapMillis(config.manualAssistAutopilot()),
									result.getRetryAfterMillis());
							}
						}
						log.debug("GpPilot alert poll failed: {}", result.getKind());
						return;
					}
					synchronized (this)
					{
						retryAfterAt = 0;
					}
					AlertResponse response = result.getValue();
					List<AlertItem> fresh = deduplicator.takeNew(response == null ? null : response.items,
						config.maxAlertsPerCheck(), config.alertCooldown() * 60_000L);
					if (fresh.isEmpty())
					{
						return;
					}
					synchronized (this)
					{
						rollDay();
						todayCount += fresh.size();
						for (int i = fresh.size() - 1; i >= 0; i--)
						{
							AlertItem item = fresh.get(i);
							history.add(0, item);
						}
						while (history.size() > 50)
						{
							history.remove(history.size() - 1);
						}
					}
					for (AlertItem item : fresh)
					{
						deliver(item);
					}
					onAlerts.accept(fresh);
				}
				finally
				{
					finishCheck();
				}
			});
		}
		catch (RuntimeException e)
		{
			finishCheck();
			log.debug("GpPilot alert poll could not be started", e);
		}
	}

	private synchronized void finishCheck()
	{
		requestInFlight = false;
	}

	private Map<String, Object> buildParameters()
	{
		Map<String, Object> params = new LinkedHashMap<>();
		List<String> types = new ArrayList<>();
		if (config.alertFlips()) types.add("flip");
		if (config.alertAlch()) types.add("alch");
		if (config.alertDumps()) types.add("dump");
		if (config.alertPumps()) types.add("pump");
		params.put("types", String.join(",", types));
		if (config.cashStack() > 0) params.put("cash", config.cashStack());
		params.put("membership", config.membership().name().toLowerCase());
		params.put("risk", config.riskProfile().name().toLowerCase());
		if (!config.alertNameSearch().trim().isEmpty()) params.put("q", config.alertNameSearch().trim());
		params.put("limit", Math.min(25, config.maxAlertsPerCheck() * 3));
		putPositive(params, "minProfit", config.minProfit());
		putPositive(params, "minBudgetedProfit", config.minBudgetedProfit());
		putPositive(params, "minConfidence", config.minConfidence());
		putPositive(params, "minLimit", config.minLimit());
		putPositive(params, "minSpike", config.minSpike());
		putPositive(params, "minRoi", config.minRoi());
		putPositive(params, "maxRoi", config.maxRoi());
		putPositive(params, "minVolume", config.minVolume());
		putPositive(params, "maxVolume", config.maxVolume());
		putPositive(params, "minPrice", config.minPrice());
		putPositive(params, "maxPrice", config.maxPrice());
		putPositive(params, "minChange", config.minChange());
		putPositive(params, "maxChange", config.maxChange());
		String include = validIds(config.includeItemIds());
		String exclude = validIds(config.excludeItemIds());
		if (!include.isEmpty()) params.put("include", include);
		if (!exclude.isEmpty()) params.put("exclude", exclude);
		return params;
	}

	private void deliver(AlertItem item)
	{
		long profit = item.budgetedProfit != null ? item.budgetedProfit
			: item.netProfit == null ? 0 : item.netProfit;
		double roi = item.roiPercent == null ? 0 : item.roiPercent;
		if (config.desktopNotifications())
		{
			notifier.notify("GpPilot: " + safe(item.name) + " " + Format.signedProfit(profit)
				+ " (" + Format.percent(roi) + ")");
		}
		if (config.chatMessages())
		{
			String market = "buy " + Format.shortNumber(item.buyPrice) + " / sell "
				+ Format.shortNumber(item.sellPrice) + ", " + Format.signedProfit(item.netProfit)
				+ " gp each (" + Format.percent(item.roiPercent) + ").";
			String message = new ChatMessageBuilder()
				.append(GpPilotTheme.CHAT_PREFIX, "[GpPilot] ")
				.append(GpPilotTheme.CHAT_PRIMARY, safe(item.name) + " — " + market + " ")
				.append(GpPilotTheme.CHAT_SECONDARY, safe(item.reason))
				.build();
			clientThread.invoke(() -> chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(message)
				.build()));
		}
	}

	private boolean hasTypes()
	{
		return config.alertFlips() || config.alertAlch() || config.alertDumps() || config.alertPumps();
	}

	private static void putPositive(Map<String, Object> params, String key, Number value)
	{
		if (value != null && Double.isFinite(value.doubleValue()) && value.doubleValue() > 0)
		{
			params.put(key, value);
		}
	}

	private static String validIds(String value)
	{
		if (value == null)
		{
			return "";
		}

		java.util.LinkedHashSet<Integer> ids = new java.util.LinkedHashSet<>();
		for (String token : value.split(","))
		{
			try
			{
				int id = Integer.parseInt(token.trim());
				if (id > 0)
				{
					ids.add(id);
				}
			}
			catch (NumberFormatException ignored)
			{
				// Invalid configured IDs are omitted and surfaced in the panel warning.
			}
			if (ids.size() == 200)
			{
				break;
			}
		}
		List<String> strings = new ArrayList<>();
		for (Integer id : ids) strings.add(id.toString());
		return String.join(",", strings);
	}

	private static boolean hasInvalidIds(String value)
	{
		if (value == null || value.trim().isEmpty())
		{
			return false;
		}
		java.util.Set<Integer> ids = new java.util.HashSet<>();
		for (String token : value.split(","))
		{
			if (token.trim().isEmpty()) continue;
			try
			{
				int id = Integer.parseInt(token.trim());
				if (id <= 0 || !ids.add(id) || ids.size() > 200) return true;
			}
			catch (NumberFormatException e)
			{
				return true;
			}
		}
		return false;
	}

	private static String safe(String value)
	{
		return value == null ? "Unknown item" : value;
	}
}
