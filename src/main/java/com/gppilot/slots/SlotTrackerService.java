package com.gppilot.slots;

import com.gppilot.GpPilotConfig;
import com.gppilot.ui.GpPilotTheme;
import com.gppilot.api.ApiResult;
import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.PriceItem;
import com.gppilot.api.dto.PriceResponse;
import com.gppilot.util.Format;
import com.google.gson.Gson;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.WorldType;
import net.runelite.api.ChatMessageType;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.Notification;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ClientUI;

public final class SlotTrackerService
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SlotTrackerService.class);
	private final Client client;
	private final ItemManager itemManager;
	private final GpPilotConfig config;
	private final ScheduledExecutorService executor;
	private final GpPilotClient api;
	private final ConfigManager configManager;
	private final Gson gson;
	private final Notifier notifier;
	private final ChatMessageManager chatMessageManager;
	private final ClientThread clientThread;
	private final ClientUI clientUI;
	private final Supplier<Boolean> loggedIn;
	private final Consumer<View> onUpdate;
	private final ConcurrentHashMap<Integer, SlotSnapshot> snapshots = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Integer, PriceItem> prices = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Integer, SlotStatus> statuses = new ConcurrentHashMap<>();
	private final SlotTransitionTracker transitions = new SlotTransitionTracker();
	private final SlotReferenceStore references;
	private final SlotCostBasisStore costBasis;
	private volatile Set<Integer> missingIds = Collections.emptySet();
	private volatile boolean online;
	private volatile boolean failed;
	private volatile boolean memberWorld;
	private volatile int failures;
	private volatile long priceUpdatedAt;
	private volatile long offlineAt;
	private volatile long loginTick;
	private volatile int setupItemId = -1;
	private volatile ScheduledFuture<?> pollSchedule;
	private volatile ScheduledFuture<?> refreshSoon;
	private volatile boolean stopped;
	private volatile View publishedView;

	public SlotTrackerService(Client client, ItemManager itemManager, GpPilotConfig config, ScheduledExecutorService executor,
		GpPilotClient api, ConfigManager configManager, Gson gson, Notifier notifier,
		ChatMessageManager chatMessageManager, ClientThread clientThread, ClientUI clientUI,
		Supplier<Boolean> loggedIn, Consumer<View> onUpdate)
	{
		this.client = client;
		this.itemManager = itemManager;
		this.config = config;
		this.executor = executor;
		this.api = api;
		this.configManager = configManager;
		this.gson = gson;
		this.notifier = notifier;
		this.chatMessageManager = chatMessageManager;
		this.clientThread = clientThread;
		this.clientUI = clientUI;
		this.loggedIn = loggedIn;
		this.onUpdate = onUpdate;
		this.references = new SlotReferenceStore(configManager, gson);
		this.costBasis = new SlotCostBasisStore(configManager, gson);
	}

	public synchronized void start()
	{
		stopped = false;
		reschedule();
	}

	public synchronized void stop()
	{
		stopped = true;
		cancelSchedules();
		api.cancel(GpPilotClient.Tab.SLOTS);
	}

	public synchronized void reschedule()
	{
		if (pollSchedule != null)
		{
			pollSchedule.cancel(false);
			pollSchedule = null;
		}
		if (stopped || !config.slotTrackerEnabled())
		{
			api.cancel(GpPilotClient.Tab.SLOTS);
			publish();
			return;
		}
		long interval = failures >= 3 ? 5 * 60L : Math.max(60, config.slotCheckSeconds());
		pollSchedule = executor.scheduleAtFixedRate(this::poll, interval, interval, TimeUnit.SECONDS);
		publish();
	}

	public void refreshNow()
	{
		poll();
	}

	public void onConfigChanged()
	{
		reschedule();
		evaluateAndPublish(false);
	}

	public View getView()
	{
		View current = publishedView;
		return current == null ? createView() : current;
	}

	public Set<Integer> getActiveOfferItemIds()
	{
		Set<Integer> activeItemIds = new HashSet<>();
		for (SlotSnapshot snapshot : snapshots.values())
		{
			if (snapshot.isActive())
			{
				activeItemIds.add(snapshot.itemId);
			}
		}
		return Collections.unmodifiableSet(activeItemIds);
	}

	public void onLogin()
	{
		loginTick = client.getTickCount();
		setupItemId = -1;
		online = true;
		offlineAt = 0;
		memberWorld = client.getWorldType().contains(WorldType.MEMBERS);
		snapshots.clear();
		statuses.clear();
		transitions.clear();
		GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
		if (offers != null)
		{
			for (int slot = 0; slot < offers.length; slot++)
			{
				GrandExchangeOffer offer = offers[slot];
				if (offer != null && offer.getState() != GrandExchangeOfferState.EMPTY)
				{
					copyOffer(slot, offer, System.currentTimeMillis(), true);
				}
			}
		}
		publish();
		pollSoon();
	}

	public void onOffline()
	{
		online = false;
		offlineAt = System.currentTimeMillis();
		publish();
	}

	public void onOfferChanged(int slot, GrandExchangeOffer offer)
	{
		if (!online || offer == null)
		{
			return;
		}
		if (offer.getState() == GrandExchangeOfferState.EMPTY
			&& isTransientEmptyDuringLogin(client.getTickCount(), loginTick))
		{
			return;
		}
		if (offer.getState() == GrandExchangeOfferState.EMPTY)
		{
			snapshots.remove(slot);
			prices.remove(slot);
			statuses.remove(slot);
			references.clear(slot);
			costBasis.clearOffer(slot);
			transitions.clear(slot);
		}
		else
		{
			copyOffer(slot, offer, System.currentTimeMillis(), false);
		}
		publish();
		pollSoon();
	}

	private void copyOffer(int slot, GrandExchangeOffer offer, long changedAt, boolean loginSnapshot)
	{
		SlotSnapshot.OfferState state = mapState(offer.getState());
		if (state == SlotSnapshot.OfferState.EMPTY)
		{
			snapshots.remove(slot);
			return;
		}
		SlotSnapshot previous = snapshots.get(slot);
		net.runelite.api.ItemComposition itemComposition = itemManager.getItemComposition(offer.getItemId());
		String itemName = itemComposition == null ? null : itemComposition.getName();
		SlotSnapshot next = new SlotSnapshot(slot, offer.getItemId(), itemName, offer.getPrice(),
			offer.getTotalQuantity(), offer.getQuantitySold(), offer.getSpent(), state, changedAt);
		if (previous != null && previous.sameOffer(next))
		{
			next = new SlotSnapshot(slot, next.itemId, next.itemName, next.price, next.totalQuantity,
				next.quantitySold, next.spent, next.state, previous.lastChangedMillis);
		}
		else if (previous != null)
		{
			references.clear(slot);
			transitions.clear(slot);
		}
		snapshots.put(slot, next);
		costBasis.observe(next, loginSnapshot);
	}

	private void pollSoon()
	{
		if (stopped || !config.slotTrackerEnabled() || !loggedIn.get())
		{
			return;
		}
		ScheduledFuture<?> old = refreshSoon;
		if (old != null) old.cancel(false);
		refreshSoon = executor.schedule(this::poll, 2, TimeUnit.SECONDS);
	}

	private void poll()
	{
		if (stopped || !config.slotTrackerEnabled() || !loggedIn.get())
		{
			return;
		}
		Set<Integer> ids = new TreeSet<>();
		for (SlotSnapshot snapshot : snapshots.values())
		{
			if (snapshot.isActive()) ids.add(snapshot.itemId);
		}
		if (setupItemId > 0) ids.add(setupItemId);
		if (ids.isEmpty()) return;

		api.fetchPrices(ids, this::handlePrices);
	}

	public void setSetupItemId(int itemId)
	{
		int nextItemId = itemId > 0 ? itemId : -1;
		if (setupItemId == nextItemId)
		{
			return;
		}
		setupItemId = nextItemId;
		if (nextItemId > 0)
		{
			pollSoon();
		}
	}

	public PriceItem getPrice(int itemId)
	{
		return prices.get(itemId);
	}

	public SlotCostBasisLedger.CostBasis getCostBasis(int itemId)
	{
		return costBasis.get(itemId);
	}

	public String getItemName(int itemId, PriceItem price)
	{
		if (price != null && price.name != null && !price.name.trim().isEmpty())
		{
			return price.name;
		}
		net.runelite.api.ItemComposition composition = itemManager.getItemComposition(itemId);
		return composition == null || composition.getName() == null
			? "Item " + itemId : composition.getName();
	}

	private void handlePrices(ApiResult<PriceResponse> result)
	{
		if (stopped) return;
		if (!result.isSuccess() || result.getValue() == null)
		{
			failures++;
			failed = true;
			log.debug("GpPilot slot price poll failed: {}", result.getKind());
			if (failures == 3) reschedule();
			evaluateAndPublish(false);
			return;
		}

		PriceResponse response = result.getValue();
		if (response.items != null)
		{
			for (PriceItem price : response.items)
			{
				if (price != null && price.id != null) prices.put(price.id, price);
			}
		}
		Set<Integer> returnedMissing = response.missingIds == null
			? Collections.emptySet() : new TreeSet<>(response.missingIds);
		for (Integer missing : returnedMissing) prices.remove(missing);
		missingIds = Collections.unmodifiableSet(returnedMissing);
		priceUpdatedAt = parseTime(response.priceUpdatedAt);
		boolean wasBackedOff = failures >= 3;
		failures = 0;
		failed = false;
		if (wasBackedOff) reschedule();
		evaluateAndPublish(true);
	}

	private void evaluateAndPublish(boolean notify)
	{
		long now = System.currentTimeMillis();
		Map<Integer, SlotStatus> current = new ConcurrentHashMap<>();
		for (SlotSnapshot offer : snapshots.values())
		{
			PriceItem price = prices.get(offer.itemId);
			SlotReferenceStore.Reference reference = references.ensure(offer, price);
			SlotStatus status = failed && price == null
				? new SlotStatus(SlotStatus.Kind.UNKNOWN, 0, null, reference.referencePrice, null, null,
					"Price data unavailable")
				: SlotEvaluator.evaluate(offer, price, missingIds, reference.referencePrice,
					config.slotTolerancePercent(), config.slotStaleMinutes(), config.slotMoveThresholdPercent(),
					config.slotMoveMinGp(), now);
			current.put(offer.slot, status);
		}
		statuses.clear();
		statuses.putAll(current);
		if (notify && online && loggedIn.get())
		{
			deliverTransitions(transitions.update(current, now,
				config.slotNotifyCooldownMinutes() * 60_000L));
		}
		publish();
	}

	private void deliverTransitions(List<SlotTransitionTracker.Transition> events)
	{
		if (events.isEmpty() || !config.slotNotificationsEnabled() || !config.slotTrackerEnabled()
			|| (config.slotOnlyWhenUnfocused() && clientUI.isFocused()))
		{
			return;
		}
		List<String> labels = new ArrayList<>();
		List<String> chatLines = new ArrayList<>();
		Notification notification = Notification.OFF;
		for (SlotTransitionTracker.Transition event : events)
		{
			SlotSnapshot offer = snapshots.get(event.slot);
			if (offer == null) continue;
			Notification selected = event.marketMoved ? config.slotNotifyMoved() : notificationFor(event.kind);
			if (selected == Notification.OFF) continue;
			if (notification == Notification.OFF) notification = selected;
			PriceItem price = prices.get(offer.itemId);
			String name = price == null || price.name == null ? "Item " + offer.itemId : price.name;
			labels.add(name + " " + transitionDetail(event, offer));
			chatLines.add(chatLine(name, event, offer, price));
		}
		if (labels.isEmpty()) return;

		String message = labels.size() == 1 ? "GpPilot: " + labels.get(0)
			: "GpPilot: " + labels.size() + " offers need attention (" + String.join(", ", labels) + ")";
		notifier.notify(notification, message);
		if (config.slotChatMessage())
		{
			String chat = new ChatMessageBuilder().append(GpPilotTheme.CHAT_PREFIX, "[GpPilot] ")
				.append(GpPilotTheme.CHAT_PRIMARY, String.join("; ", chatLines)).build();
			clientThread.invoke(() -> chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE).runeLiteFormattedMessage(chat).build()));
		}
	}

	private Notification notificationFor(SlotStatus.Kind kind)
	{
		switch (kind)
		{
			case OUTBID:
			case UNDERCUT:
				return config.slotNotifyOutbid();
			case OVERPAYING:
			case UNDERPRICED:
				return config.slotNotifyOverpaying();
			case COMPLETE:
				return config.slotNotifyComplete();
			default:
				return Notification.OFF;
		}
	}

	private String shortStatus(SlotTransitionTracker.Transition event)
	{
		if (event.marketMoved) return "market moved";
		switch (event.kind)
		{
			case OUTBID: return "buy outbid";
			case UNDERCUT: return "sell undercut";
			case OVERPAYING: return "buy overpaying";
			case UNDERPRICED: return "sell underpriced";
			case COMPLETE: return "offer complete";
			default: return event.status.label;
		}
	}

	private String chatLine(String name, SlotTransitionTracker.Transition event, SlotSnapshot offer, PriceItem price)
	{
		return name + " " + transitionDetail(event, offer);
	}

	private String transitionDetail(SlotTransitionTracker.Transition event, SlotSnapshot offer)
	{
		if (event.marketMoved && event.status.movePercent != null)
		{
			String movement = (event.status.movePercent < 0 ? "−" : "+")
				+ com.gppilot.util.Format.percent(Math.abs(event.status.movePercent));
			return "market " + movement + " since you placed your " + (offer.isBuy ? "buy" : "sell");
		}
		if (event.kind == SlotStatus.Kind.COMPLETE)
		{
			return (offer.isBuy ? "buy" : "sell") + " complete · "
				+ Format.exactNumber(offer.quantitySold) + (offer.isBuy ? " bought" : " sold");
		}
		return (offer.isBuy ? "buy " : "sell ") + shortStatus(event)
			+ " · market " + Format.exactNumber(event.status.marketReferencePrice)
			+ ", you " + Format.exactNumber(offer.price);
	}

	private void publish()
	{
		View view = createView();
		publishedView = view;
		SwingUtilities.invokeLater(() -> {
			if (!stopped) onUpdate.accept(view);
		});
	}

	private View createView()
	{
		List<SlotDisplay> displays = new ArrayList<>();
		int count = memberWorld ? 8 : 3;
		for (Integer slot : snapshots.keySet())
		{
			count = Math.max(count, slot + 1);
		}
		count = Math.min(8, count);
		for (int slot = 0; slot < count; slot++)
		{
			SlotSnapshot offer = snapshots.get(slot);
			if (offer == null)
			{
				displays.add(new SlotDisplay(slot, null, null, null, null));
			}
			else
			{
				displays.add(new SlotDisplay(slot, offer, prices.get(offer.itemId), statuses.get(offer.slot),
					costBasis.get(offer.itemId)));
			}
		}
		int active = 0;
		int attention = 0;
		long value = 0;
		for (SlotDisplay display : displays)
		{
			if (display.offer != null && display.offer.isActive())
			{
				active++;
				if (display.status != null && display.status.needsAttention()) attention++;
				value += display.offer.spent;
			}
		}
		displays.sort(Comparator.comparingInt(display -> display.slot));
		return new View(config.slotTrackerEnabled(), online, failed, offlineAt, priceUpdatedAt,
			active, attention, value, Collections.unmodifiableList(displays), failures);
	}

	private synchronized void cancelSchedules()
	{
		setupItemId = -1;
		if (pollSchedule != null) pollSchedule.cancel(true);
		if (refreshSoon != null) refreshSoon.cancel(true);
		pollSchedule = null;
		refreshSoon = null;
	}

	private static SlotSnapshot.OfferState mapState(GrandExchangeOfferState state)
	{
		if (state == GrandExchangeOfferState.BUYING) return SlotSnapshot.OfferState.BUYING;
		if (state == GrandExchangeOfferState.SELLING) return SlotSnapshot.OfferState.SELLING;
		if (state == GrandExchangeOfferState.BOUGHT) return SlotSnapshot.OfferState.BOUGHT;
		if (state == GrandExchangeOfferState.SOLD) return SlotSnapshot.OfferState.SOLD;
		if (state == GrandExchangeOfferState.CANCELLED_BUY) return SlotSnapshot.OfferState.CANCELLED_BUY;
		if (state == GrandExchangeOfferState.CANCELLED_SELL) return SlotSnapshot.OfferState.CANCELLED_SELL;
		return SlotSnapshot.OfferState.EMPTY;
	}

	public static boolean isTransientEmptyDuringLogin(long currentTick, long loginTick)
	{
		return currentTick <= loginTick + 1;
	}

	private static long parseTime(String value)
	{
		if (value == null) return 0;
		try
		{
			return Instant.parse(value).toEpochMilli();
		}
		catch (DateTimeParseException e)
		{
			log.debug("Invalid GpPilot price timestamp", e);
			return 0;
		}
	}

	public static final class SlotDisplay
	{
		public final int slot;
		public final SlotSnapshot offer;
		public final PriceItem price;
		public final SlotStatus status;
		public final SlotCostBasisLedger.CostBasis costBasis;

		private SlotDisplay(int slot, SlotSnapshot offer, PriceItem price, SlotStatus status,
			SlotCostBasisLedger.CostBasis costBasis)
		{
			this.slot = slot;
			this.offer = offer;
			this.price = price;
			this.status = status;
			this.costBasis = costBasis;
		}
	}

	public static final class View
	{
		public final boolean enabled;
		public final boolean online;
		public final boolean failed;
		public final long offlineAt;
		public final long priceUpdatedAt;
		public final int active;
		public final int attention;
		public final long value;
		public final List<SlotDisplay> slots;
		public final int failures;

		private View(boolean enabled, boolean online, boolean failed, long offlineAt, long priceUpdatedAt,
			int active, int attention, long value, List<SlotDisplay> slots, int failures)
		{
			this.enabled = enabled;
			this.online = online;
			this.failed = failed;
			this.offlineAt = offlineAt;
			this.priceUpdatedAt = priceUpdatedAt;
			this.active = active;
			this.attention = attention;
			this.value = value;
			this.slots = slots;
			this.failures = failures;
		}
	}
}
