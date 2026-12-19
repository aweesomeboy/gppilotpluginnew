package com.gppilot.ui;

import com.gppilot.GpPilotConfig;
import com.gppilot.api.ApiResult;
import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.AlertItem;
import com.gppilot.api.dto.AlchItem;
import com.gppilot.api.dto.FlipItem;
import com.gppilot.api.dto.FluxItem;
import com.gppilot.api.dto.PageResponse;
import com.gppilot.slots.SlotTrackerService;
import com.gppilot.util.Format;
import java.awt.Color;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.HierarchyEvent;
import java.awt.Insets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.LinkBrowser;

public final class GpPilotPanel extends PluginPanel
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GpPilotPanel.class);
	private static final int PAGE_SIZE = 50;
	private static final long FRESHNESS_MILLIS = 60_000L;
	private static final String[] TAB_NAMES = {"Flips", "Alch", "Flux", "Slots", "Alerts"};
	private static final List<String> HERB_SEARCH_TERMS = Arrays.asList("guam", "marrentill", "tarromin",
		"harralander", "ranarr", "toadflax", "irit", "avantoe", "kwuarm", "snapdragon", "cadantine",
		"lantadyme", "dwarf weed", "torstol", "huasca");
	private static final Set<String> HERB_ITEM_NAMES = new HashSet<>(Arrays.asList(
		"guam leaf", "grimy guam leaf", "marrentill", "grimy marrentill", "tarromin", "grimy tarromin",
		"harralander", "grimy harralander", "ranarr weed", "grimy ranarr weed", "toadflax", "grimy toadflax",
		"irit leaf", "grimy irit leaf",
		"avantoe", "grimy avantoe", "kwuarm", "grimy kwuarm", "snapdragon", "grimy snapdragon",
		"cadantine", "grimy cadantine", "lantadyme", "grimy lantadyme", "dwarf weed", "grimy dwarf weed",
		"torstol", "grimy torstol", "huasca", "grimy huasca"));

	private final GpPilotClient api;
	private final SlotTrackerService slotTrackerService;
	private final GpPilotConfig config;
	private final ConfigManager configManager;
	private final GpPilotTheme theme;
	private final ItemManager itemManager;
	private final ItemIconLoader iconLoader;
	private final BiConsumer<Integer, String> onSearchInGrandExchange;
	private final HeaderBar header;
	private final JPanel tabButtons = new JPanel(new GridLayout(1, 5, 0, 0));
	private final JPanel tabPages = new JPanel(new CardLayout());
	private final JPanel toolbarSlot = new JPanel(new BorderLayout())
	{
		@Override
		public Dimension getMaximumSize()
		{
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}
	};
	private final Map<GpPilotClient.Tab, TabState> states = new EnumMap<>(GpPilotClient.Tab.class);
	private final Map<GpPilotClient.Tab, PanelTab> buttons = new EnumMap<>(GpPilotClient.Tab.class);
	private final Set<String> unseen = new LinkedHashSet<>();
	private List<AlertItem> alertHistory = Collections.emptyList();
	private final AlertsTab alertsTab;
	private final SlotsTab slotsTab;
	private final KpiStrip kpis;
	private JLabel alertsSummary;
	private JCheckBox manualAssistToggle;
	private JPanel queueControlRow;
	private JLabel queueSummary;
	private JButton skipQueuedItem;
	private JToggleButton pinQueuedItem;
	private JToggleButton pauseQueue;
	private ManualAssistQueue.State manualAssistQueueState;
	private int alertsToday;
	private Runnable alertRefresh = () -> { };
	private Runnable skipQueueAction = () -> { };
	private Runnable pinQueueAction = () -> { };
	private Consumer<Boolean> pauseQueueAction = ignored -> { };
	private GpPilotClient.Tab selected = GpPilotClient.Tab.FLIPS;

	public GpPilotPanel(GpPilotClient api, GpPilotConfig config, ConfigManager configManager,
		ItemManager itemManager, GpPilotTheme theme, java.util.concurrent.ScheduledExecutorService executor,
		SlotTrackerService slotTrackerService, ItemIconLoader iconLoader,
		BiConsumer<Integer, String> onSearchInGrandExchange)
	{
		super(false);
		this.api = api;
		this.slotTrackerService = slotTrackerService;
		this.config = config;
		this.configManager = configManager;
		this.itemManager = itemManager;
		this.theme = theme;
		this.iconLoader = iconLoader;
		this.onSearchInGrandExchange = onSearchInGrandExchange;
		setLayout(new BorderLayout(0, 4));
		setBackground(theme.PANEL);
		setBorder(BorderFactory.createEmptyBorder(theme.PANEL_PADDING, theme.PANEL_PADDING,
			theme.PANEL_PADDING, theme.PANEL_PADDING));
		setPreferredSize(new Dimension(PluginPanel.PANEL_WIDTH, 570));
		kpis = new KpiStrip(theme);
		slotsTab = new SlotsTab(theme, itemManager, configManager);
		addHierarchyListener(event -> {
			if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing())
			{
				SwingUtilities.invokeLater(this::loadVisibleTabIfNeeded);
			}
		});
		header = new HeaderBar(theme, itemManager, () -> {
			if (selected == GpPilotClient.Tab.ALERTS) alertRefresh.run();
			else refreshCurrent(false, false);
		});
		tabButtons.setOpaque(false);
		tabButtons.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, theme.BORDER));

		for (GpPilotClient.Tab tab : new GpPilotClient.Tab[]{GpPilotClient.Tab.FLIPS, GpPilotClient.Tab.ALCH, GpPilotClient.Tab.FLUX})
		{
			TabState state = createState(tab, executor);
			states.put(tab, state);
		}
		alertsTab = new AlertsTab(theme, itemManager, iconLoader, this::updateAlertFilter,
			onSearchInGrandExchange,
			() -> configManager.setConfiguration("gppilot", "enableAlerts", true));
		buildTabs();
		buildPages();
		JPanel top = new JPanel();
		top.setOpaque(false);
		top.setLayout(new javax.swing.BoxLayout(top, javax.swing.BoxLayout.Y_AXIS));
		top.add(header);
		top.add(kpis);
		top.add(tabButtons);
		toolbarSlot.setOpaque(false);
		top.add(toolbarSlot);
		add(top, BorderLayout.NORTH);
		add(tabPages, BorderLayout.CENTER);
		add(buildFooter(), BorderLayout.SOUTH);
		selectTab(parseTab(config.lastTab()), false);
	}

	public void refreshVisibleIfOld()
	{
		if (!isShowing() || selected == GpPilotClient.Tab.ALERTS || selected == GpPilotClient.Tab.SLOTS)
		{
			return;
		}
		TabState state = states.get(selected);
		if (!config.autoRefresh() && state.lastFetched > 0) return;
		long now = System.currentTimeMillis();
		if (state.loading || state.validationRejected || now < state.nextRetryAt || now < state.retryAfterAt
			|| now - state.lastAutomaticRequest < FRESHNESS_MILLIS)
		{
			return;
		}
		long wait = Math.max(config.refreshMinutes() * 60_000L, FRESHNESS_MILLIS);
		if (state.lastFetched == 0 || now - state.lastFetched >= wait)
		{
			state.lastAutomaticRequest = now;
			refreshCurrent(false, false);
		}
		refreshBadge();
	}

	public void refreshForConfigChange()
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(this::refreshForConfigChange);
			return;
		}
		if (selected == GpPilotClient.Tab.ALERTS)
		{
			alertsTab.setEnabled(alertsEnabled());
			if (manualAssistToggle != null)
			{
				manualAssistToggle.setSelected(config.manualAssistAutopilot());
			}
		}
		else
		{
			refreshCurrent(false, false);
		}
	}

	private void loadVisibleTabIfNeeded()
	{
		if (isShowing() && selected != GpPilotClient.Tab.ALERTS && selected != GpPilotClient.Tab.SLOTS)
		{
			TabState state = states.get(selected);
			if (state.lastFetched == 0) refreshCurrent(false, false);
		}
	}

	public void updateSharedConfig()
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(this::updateSharedConfig);
			return;
		}
		for (TabState state : states.values()) state.filters.applyConfigDefaults();
	}

	public void updateAlerts(List<AlertItem> history, List<AlertItem> fresh, int todayCount)
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(() -> updateAlerts(history, fresh, todayCount));
			return;
		}
		alertHistory = history == null ? Collections.emptyList() : new ArrayList<>(history);
		alertsToday = todayCount;
		for (AlertItem alert : fresh)
		{
			if (selected != GpPilotClient.Tab.ALERTS && alert.alertKey != null) unseen.add(alert.alertKey);
		}
		alertsTab.update(alertHistory, unseen);
		updateAlertSummary();
		refreshBadge();
		updateKpis();
	}

	public void setAlertWarning(String message)
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(() -> setAlertWarning(message));
			return;
		}
		alertsTab.setWarning(message);
	}

	public void setAlertRefreshAction(Runnable action)
	{
		alertRefresh = action == null ? () -> { } : action;
	}

	public void setManualAssistQueueActions(Runnable skip, Runnable togglePin, Consumer<Boolean> pause)
	{
		skipQueueAction = skip == null ? () -> { } : skip;
		pinQueueAction = togglePin == null ? () -> { } : togglePin;
		pauseQueueAction = pause == null ? ignored -> { } : pause;
	}

	public void updateManualAssistQueue(ManualAssistQueue.State state)
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(() -> updateManualAssistQueue(state));
			return;
		}
		manualAssistQueueState = state;
		if (queueSummary == null)
		{
			return;
		}

		if (state == null || state.current == null)
		{
			queueSummary.setText(state != null && state.paused ? "Paused - queue empty" : "Queue empty");
			queueSummary.setToolTipText(null);
		}
		else
		{
			queueSummary.setText((state.paused ? "Paused - " : "")
				+ (state.pinned ? "Pinned: " : "Next: ") + state.current.itemName
				+ (state.size > 1 ? " (+" + (state.size - 1) + ")" : ""));
			queueSummary.setToolTipText(state.current.itemName + " | score "
				+ (Double.isFinite(state.current.score) ? Format.exactNumber(state.current.score) : "n/a")
				+ " | " + state.size + " queued");
		}
		skipQueuedItem.setEnabled(state != null && state.size > 0);
		pinQueuedItem.setEnabled(state != null && state.size > 0);
		pinQueuedItem.setSelected(state != null && state.pinned);
		pauseQueue.setSelected(state != null && state.paused);
		queueControlRow.revalidate();
		queueControlRow.repaint();
	}

	public void setSlotRefreshAction(Runnable action)
	{
		slotsTab.setRefreshAction(action);
	}

	public void updateSlots(SlotTrackerService.View view)
	{
		slotsTab.update(view);
		updateSlotsBadge();
		if (selected == GpPilotClient.Tab.SLOTS)
		{
			header.setUpdated(view.priceUpdatedAt > 0 ? view.priceUpdatedAt : view.offlineAt);
			header.setFailed(view.failed);
			header.setLoading(false);
			updateKpis();
		}
	}

	public void clearUnseenAlerts()
	{
		unseen.clear();
		alertsTab.update(alertHistory, unseen);
		updateAlertSummary();
		refreshBadge();
		updateKpis();
	}

	public void dispose()
	{
		header.dispose();
		for (TabState state : states.values())
		{
			state.filters.dispose();
			api.cancel(state.tab);
		}
	}

	private void buildTabs()
	{
		for (GpPilotClient.Tab tab : GpPilotClient.Tab.values())
		{
			PanelTab button = new PanelTab(tab, TAB_NAMES[tab.ordinal()], theme, itemManager,
				() -> selectTab(tab, true));
			buttons.put(tab, button);
			tabButtons.add(button);
		}
		refreshBadge();
	}

	private void buildPages()
	{
		for (GpPilotClient.Tab tab : new GpPilotClient.Tab[]{GpPilotClient.Tab.FLIPS, GpPilotClient.Tab.ALCH, GpPilotClient.Tab.FLUX})
		{
			TabState state = states.get(tab);
			JPanel page = new JPanel(new BorderLayout(0, 4));
			page.setOpaque(false);
			state.summary.setFont(theme.smallFont);
			state.summary.setForeground(theme.SECONDARY);
			JPanel body = new JPanel(new BorderLayout(0, 4));
			body.setOpaque(false);
			body.add(state.bannerSlot, BorderLayout.NORTH);
			body.add(state.results, BorderLayout.CENTER);
			page.add(body, BorderLayout.CENTER);
			state.results.setLoadMoreAction(() -> {
				if (selected == tab) refreshCurrent(false, true);
			});
			tabPages.add(page, tab.name());
		}
		tabPages.add(slotsTab, GpPilotClient.Tab.SLOTS.name());
		JPanel alertPage = new JPanel(new BorderLayout(0, 4));
		alertPage.setOpaque(false);
		alertsSummary = new JLabel("0 new · 0 today");
		alertsSummary.setFont(theme.smallFont);
		alertsSummary.setForeground(theme.SECONDARY);
		alertPage.add(alertsTab, BorderLayout.CENTER);
		tabPages.add(alertPage, GpPilotClient.Tab.ALERTS.name());
		alertsTab.setEnabled(alertsEnabled());
	}

	private JPanel buildFooter()
	{
		JPanel footer = new JPanel(new BorderLayout(4, 0));
		footer.setBackground(theme.FOOTER_BACKGROUND);
		footer.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0,
			theme.HAIRLINE), BorderFactory.createEmptyBorder(4, 4, 4, 4)));
		JLabel source = new JLabel("Prices: OSRS Wiki · info only");
		source.setFont(theme.smallFont);
		source.setForeground(theme.SECONDARY);
		JButton website = new JButton("gppilot ↗");
		website.setFont(theme.smallFont);
		website.setForeground(theme.HIGHLIGHT);
		website.setContentAreaFilled(false);
		website.setBorderPainted(false);
		website.addActionListener(event -> LinkBrowser.browse("https://gppilot.lovable.app"));
		footer.add(source, BorderLayout.WEST);
		footer.add(website, BorderLayout.EAST);
		return footer;
	}

	private TabState createState(GpPilotClient.Tab tab, java.util.concurrent.ScheduledExecutorService executor)
	{
		TabState state = new TabState(tab, theme, itemManager, iconLoader, this::updateAlertFilter,
			onSearchInGrandExchange);
		state.filters = new FilterBar(tab, config, theme, executor, manual -> {
			state.offset = 0;
			if (selected == tab) refreshCurrent(manual, false);
		}, () -> cancelPending(state));
		return state;
	}

	private void cancelPending(TabState state)
	{
		api.cancel(state.tab);
		state.requestGeneration++;
		if (state.loading)
		{
			state.loading = false;
			state.results.setLoading(false);
			if (selected == state.tab) header.setLoading(false);
		}
	}

	private void selectTab(GpPilotClient.Tab tab, boolean persist)
	{
		selected = tab;
		((CardLayout) tabPages.getLayout()).show(tabPages, tab.name());
		for (Map.Entry<GpPilotClient.Tab, PanelTab> entry : buttons.entrySet())
		{
			entry.getValue().setSelectedTab(entry.getKey() == tab);
		}
		if (persist)
		{
			configManager.setConfiguration("gppilot", "lastTab", TAB_NAMES[tab.ordinal()]);
		}
		if (tab == GpPilotClient.Tab.ALERTS)
		{
			toolbarSlot.removeAll();
			JPanel alertToolbar = new JPanel();
			alertToolbar.setOpaque(false);
			alertToolbar.setLayout(new javax.swing.BoxLayout(alertToolbar, javax.swing.BoxLayout.Y_AXIS));
			JPanel alertHeader = new JPanel(new BorderLayout());
			alertHeader.setOpaque(false);
			JPanel alertStatus = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 0));
			alertStatus.setOpaque(false);
			alertStatus.add(alertsSummary);
			manualAssistToggle = new JCheckBox("Auto");
			manualAssistToggle.setOpaque(false);
			manualAssistToggle.setForeground(theme.ACCENT);
			manualAssistToggle.setFont(theme.smallFont);
			manualAssistToggle.setMargin(new Insets(0, 0, 0, 0));
			manualAssistToggle.setSelected(config.manualAssistAutopilot());
			manualAssistToggle.setToolTipText("Autopilot (manual assist): poll alerts every 10 seconds and queue the top new recommendation. You perform all GE actions.");
			manualAssistToggle.getAccessibleContext().setAccessibleName("Autopilot (manual assist)");
			manualAssistToggle.addActionListener(event -> {
				configManager.setConfiguration("gppilot", "manualAssistAutopilot", manualAssistToggle.isSelected());
			});
			alertStatus.add(manualAssistToggle);
			alertHeader.add(alertStatus, BorderLayout.WEST);
			JButton markRead = new JButton("Mark all read");
			markRead.setFont(theme.smallFont);
			markRead.setMargin(new Insets(0, 1, 0, 1));
			markRead.setForeground(theme.ACCENT);
			markRead.setContentAreaFilled(false);
			markRead.setBorderPainted(false);
			markRead.addActionListener(event -> clearUnseenAlerts());
			alertHeader.add(markRead, BorderLayout.EAST);
			alertToolbar.add(alertHeader);
			queueControlRow = new JPanel(new BorderLayout(2, 0));
			queueControlRow.setOpaque(false);
			queueSummary = new JLabel("Queue empty");
			queueSummary.setFont(theme.smallFont);
			queueSummary.setForeground(theme.SECONDARY);
			queueControlRow.add(queueSummary, BorderLayout.CENTER);
			JPanel queueActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 1, 0));
			queueActions.setOpaque(false);
			skipQueuedItem = new JButton("Skip");
			pinQueuedItem = new JToggleButton("Pin");
			pauseQueue = new JToggleButton("Pause");
			for (AbstractButton button : new AbstractButton[]{skipQueuedItem, pinQueuedItem, pauseQueue})
			{
				button.setFont(theme.smallFont);
				button.setMargin(new Insets(0, 2, 0, 2));
				button.setForeground(theme.ACCENT);
				button.setContentAreaFilled(false);
				button.setBorderPainted(false);
			}
			skipQueuedItem.setToolTipText("Skip the current queued recommendation");
			pinQueuedItem.setToolTipText("Keep the current item ahead of newer recommendations");
			pauseQueue.setToolTipText("Pause automatic queue intake");
			skipQueuedItem.addActionListener(event -> skipQueueAction.run());
			pinQueuedItem.addActionListener(event -> pinQueueAction.run());
			pauseQueue.addActionListener(event -> pauseQueueAction.accept(pauseQueue.isSelected()));
			queueActions.add(skipQueuedItem);
			queueActions.add(pinQueuedItem);
			queueActions.add(pauseQueue);
			queueControlRow.add(queueActions, BorderLayout.EAST);
			alertToolbar.add(queueControlRow);
			toolbarSlot.add(alertToolbar, BorderLayout.CENTER);
			clearUnseenAlerts();
			alertsTab.setEnabled(alertsEnabled());
			updateManualAssistQueue(manualAssistQueueState);
		}
		else if (tab == GpPilotClient.Tab.SLOTS)
		{
			toolbarSlot.removeAll();
			slotsTab.markViewed();
			updateSlotsBadge();
			slotsTab.setEnabledTracker(config.slotTrackerEnabled());
			updateKpis();
			header.setLoading(false);
		}
		else
		{
			toolbarSlot.removeAll();
			TabState state = states.get(tab);
			JPanel bar = new JPanel(new BorderLayout(0, 2));
			bar.setOpaque(false);
			bar.add(state.filters, BorderLayout.NORTH);
			bar.add(state.summary, BorderLayout.SOUTH);
			toolbarSlot.add(bar, BorderLayout.CENTER);
			if (state.lastFetched > 0)
			{
				header.setUpdated(state.priceUpdatedAt > 0 ? state.priceUpdatedAt : state.lastFetched);
				header.setFailed(state.failed);
			}
			if ((persist || isShowing()) && System.currentTimeMillis() - state.lastFetched >= FRESHNESS_MILLIS)
			{
				refreshCurrent(false, false);
			}
		}
		if (tab != GpPilotClient.Tab.ALERTS && tab != GpPilotClient.Tab.SLOTS)
			header.setLoading(states.get(tab).loading);
		toolbarSlot.revalidate();
		toolbarSlot.repaint();
		updateKpis();
	}

	private boolean alertsEnabled()
	{
		return config.enableAlerts() || config.manualAssistAutopilot();
	}

	private void refreshCurrent(boolean manual, boolean append)
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(() -> refreshCurrent(manual, append));
			return;
		}
		if (selected == GpPilotClient.Tab.ALERTS) return;
		if (selected == GpPilotClient.Tab.SLOTS)
		{
			slotTrackerService.refreshNow();
			return;
		}
		TabState state = states.get(selected);
		GpPilotClient.Tab tab = selected;
		String endpoint = endpoint(tab);
		Map<String, Object> parameters = state.filters.parameters();
		parameters.put("limit", PAGE_SIZE);
		boolean herbCategoryQuery = tab == GpPilotClient.Tab.FLIPS && state.filters.isHerbCategoryQuery();
		String filterKey = api.buildUrl(endpoint, parameters).toString()
			+ (herbCategoryQuery ? "|herb-category" : "");
		boolean queryChanged = !append && !Objects.equals(state.filterKey, filterKey);
		if (queryChanged)
		{
			state.filterKey = filterKey;
			state.items.clear();
			state.offset = 0;
			state.total = 0;
			state.priceUpdatedAt = 0;
			state.lastFetched = 0;
			state.errorTitle = null;
			state.errorDetails = Collections.emptyList();
			state.failed = false;
			state.hasMore = false;
			state.expiredCacheDisplayed = false;
			state.failures = 0;
			state.validationRejected = false;
			state.nextRetryAt = 0;
			state.retryAfterAt = 0;
		}
		long now = System.currentTimeMillis();
		if (now < state.retryAfterAt || (!manual && (state.validationRejected || now < state.nextRetryAt)))
		{
			return;
		}
		if (manual && !queryChanged && now - state.lastManual < 5_000L) return;
		if (manual) state.lastManual = now;
		long requestGeneration = ++state.requestGeneration;
		state.loading = true;
		state.results.setLoading(true);
		state.filters.clearErrors();
		if (manual) state.validationRejected = false;
		if (state.items.isEmpty() && !append) state.results.showSkeletons();
		state.bannerSlot.removeAll();
		header.setLoading(true);
		if (append)
		{
			parameters.put("offset", state.offset + PAGE_SIZE);
		}
		else
		{
			state.offset = 0;
		}
		switch (selected)
		{
			case FLIPS:
				if (herbCategoryQuery)
				{
					long pageOffset = append ? state.offset + PAGE_SIZE : 0;
					api.fetchPageBatch(GpPilotClient.Tab.FLIPS, "flips", herbQueryVariants(parameters),
						FlipItem.class, result -> handleResult(state, append, filterKey, requestGeneration,
							mergeHerbPages(result, parameters, pageOffset)));
				}
				else
				{
					api.fetchPage(GpPilotClient.Tab.FLIPS, "flips", parameters, FlipItem.class,
						result -> handleResult(state, append, filterKey, requestGeneration, result));
				}
				break;
			case ALCH:
				api.fetchPage(GpPilotClient.Tab.ALCH, "alch", parameters, AlchItem.class,
					result -> handleResult(state, append, filterKey, requestGeneration, result));
				break;
			case FLUX:
				api.fetchPage(GpPilotClient.Tab.FLUX, "flux", parameters, FluxItem.class,
					result -> handleResult(state, append, filterKey, requestGeneration, result));
				break;
			default:
				break;
		}
	}

	static List<Map<String, ?>> herbQueryVariants(Map<String, Object> parameters)
	{
		List<Map<String, ?>> variants = new ArrayList<>();
		for (String term : HERB_SEARCH_TERMS)
		{
			Map<String, Object> query = new LinkedHashMap<>(parameters);
			query.put("q", term);
			query.put("limit", 100);
			query.remove("offset");
			variants.add(query);
		}
		return variants;
	}

	static ApiResult<PageResponse<FlipItem>> mergeHerbPages(
		ApiResult<List<PageResponse<FlipItem>>> result, Map<String, Object> parameters, long offset)
	{
		if (!result.isSuccess())
		{
			switch (result.getKind())
			{
				case BAD_REQUEST: return ApiResult.badRequest(result.getDetails());
				case NOT_FOUND: return ApiResult.notFound();
				case RATE_LIMITED: return ApiResult.rateLimited(result.getRetryAfterMillis());
				case UNAVAILABLE: return ApiResult.unavailable();
				default: return ApiResult.networkError(result.getError());
			}
		}

		Map<String, FlipItem> itemsByKey = new LinkedHashMap<>();
		String source = null;
		String priceUpdatedAt = null;
		long newestPriceUpdate = 0;
		PageResponse.Assumptions assumptions = null;
		Object filters = null;
		for (PageResponse<FlipItem> page : result.getValue())
		{
			if (page == null) continue;
			if (source == null) source = page.source;
			if (assumptions == null) assumptions = page.assumptions;
			if (filters == null) filters = page.filters;
			long updatedAt = parseTime(page.priceUpdatedAt);
			if (updatedAt > newestPriceUpdate)
			{
				newestPriceUpdate = updatedAt;
				priceUpdatedAt = page.priceUpdatedAt;
			}
			if (page.items == null) continue;
			for (FlipItem item : page.items)
			{
				if (item == null || item.name == null
					|| !HERB_ITEM_NAMES.contains(item.name.toLowerCase(java.util.Locale.ROOT)))
				{
					continue;
				}
				String key = item.id == null
					? item.name.toLowerCase(java.util.Locale.ROOT) : item.id.toString();
				itemsByKey.putIfAbsent(key, item);
			}
		}

		List<FlipItem> items = new ArrayList<>(itemsByKey.values());
		String sort = String.valueOf(parameters.getOrDefault("sort", "potential"));
		boolean descending = !"asc".equals(parameters.get("direction"));
		items.sort((left, right) -> compareHerbItems(left, right, sort, descending));

		int from = (int) Math.min(Math.max(0, offset), items.size());
		int to = Math.min(from + PAGE_SIZE, items.size());
		PageResponse<FlipItem> merged = new PageResponse<>();
		merged.source = source;
		merged.priceUpdatedAt = priceUpdatedAt;
		merged.filters = filters;
		merged.assumptions = assumptions;
		merged.total = items.size();
		merged.offset = from;
		merged.limit = PAGE_SIZE;
		merged.count = to - from;
		merged.items = new ArrayList<>(items.subList(from, to));
		return result.isCached()
			? ApiResult.cached(merged, result.isStaleCache()) : ApiResult.success(merged);
	}

	private static int compareHerbItems(FlipItem left, FlipItem right, String sort, boolean descending)
	{
		int comparison;
		switch (sort)
		{
			case "name":
				comparison = compareNullable(left.name, right.name, String.CASE_INSENSITIVE_ORDER, descending);
				break;
			case "profit":
				comparison = compareNullable(left.netProfit, right.netProfit, Comparator.naturalOrder(), descending);
				break;
			case "roi":
				comparison = compareNullable(left.roiPercent, right.roiPercent, Comparator.naturalOrder(), descending);
				break;
			case "volume":
				comparison = compareNullable(left.volume24h, right.volume24h, Comparator.naturalOrder(), descending);
				break;
			case "low":
				comparison = compareNullable(left.buyPrice, right.buyPrice, Comparator.naturalOrder(), descending);
				break;
			case "limit":
				comparison = compareNullable(left.profitPerLimit, right.profitPerLimit, Comparator.naturalOrder(), descending);
				break;
			case "confidence":
				comparison = compareNullable(left.confidence, right.confidence, Comparator.naturalOrder(), descending);
				break;
			case "momentum":
				comparison = compareNullable(left.momentumPercent, right.momentumPercent,
					Comparator.naturalOrder(), descending);
				break;
			case "volumeSpike":
				comparison = compareNullable(left.volumeSpike, right.volumeSpike, Comparator.naturalOrder(), descending);
				break;
			case "fluxChange":
				comparison = compareNullable(left.priceChangePercent, right.priceChangePercent,
					Comparator.naturalOrder(), descending);
				break;
			default:
				Long leftPotential = left.budgetedProfit != null ? left.budgetedProfit : left.profitPerLimit;
				Long rightPotential = right.budgetedProfit != null ? right.budgetedProfit : right.profitPerLimit;
				comparison = compareNullable(leftPotential, rightPotential, Comparator.naturalOrder(), descending);
		}
		return comparison != 0 ? comparison
			: compareNullable(left.name, right.name, String.CASE_INSENSITIVE_ORDER, false);
	}

	private static <T> int compareNullable(T left, T right, Comparator<? super T> comparator, boolean descending)
	{
		if (left == null) return right == null ? 0 : 1;
		if (right == null) return -1;
		int comparison = comparator.compare(left, right);
		return descending ? -comparison : comparison;
	}

	private <T> void handleResult(TabState state, boolean append, String filterKey, long requestGeneration,
		ApiResult<PageResponse<T>> result)
	{
		SwingUtilities.invokeLater(() -> {
			if (state.requestGeneration != requestGeneration || !Objects.equals(state.filterKey, filterKey))
			{
				return;
			}
			if (!result.isStaleCache())
			{
				state.loading = false;
				state.results.setLoading(false);
			}
			if (!result.isSuccess())
			{
				log.debug("GpPilot {} request failed: {}", state.tab, result.getKind());
				state.failures++;
				state.failed = true;
				if (result.getKind() == ApiResult.Kind.BAD_REQUEST)
				{
					state.validationRejected = true;
					state.errorTitle = "A filter value was rejected";
					state.errorDetails = result.getDetails();
					state.filters.markRejected(result.getDetails());
				}
				else
				{
					long backoff = Math.min(5 * 60_000L, 5_000L << Math.min(6, state.failures - 1));
					state.nextRetryAt = System.currentTimeMillis() + backoff;
					if (result.getKind() == ApiResult.Kind.RATE_LIMITED)
					{
						state.retryAfterAt = Math.max(state.nextRetryAt, result.getRetryAfterMillis());
					}
					state.errorTitle = "GpPilot is unreachable · showing last results";
					state.errorDetails = Collections.emptyList();
				}
				renderState(state);
				return;
			}
			PageResponse<T> page = result.getValue();
			if (page == null)
			{
				log.debug("GpPilot {} request returned an empty response", state.tab);
				state.failures++;
				state.failed = true;
				state.nextRetryAt = System.currentTimeMillis()
					+ Math.min(5 * 60_000L, 5_000L << Math.min(6, state.failures - 1));
				state.errorTitle = "GpPilot is unreachable · showing last results";
				state.errorDetails = Collections.emptyList();
				renderState(state);
				return;
			}
			state.failed = false;
			state.failures = 0;
			state.validationRejected = false;
			state.nextRetryAt = 0;
			state.retryAfterAt = 0;
			state.errorTitle = null;
			state.errorDetails = Collections.emptyList();
			state.priceUpdatedAt = parseTime(page.priceUpdatedAt);
			state.expiredCacheDisplayed = result.isStaleCache();
			if (!result.isCached() || !result.isStaleCache())
			{
				state.updatedAt = System.currentTimeMillis();
				state.lastFetched = state.updatedAt;
			}
			if (!append) state.items.clear();
			if (page.items != null)
			{
				for (T item : page.items)
				{
					if (item != null) state.items.add(item);
				}
			}
			state.offset = page.offset == null ? state.offset + Math.max(0, page.count == null ? 0 : page.count) : page.offset;
			state.total = page.total == null ? state.items.size() : page.total;
			state.hasMore = state.offset + (page.count == null ? 0 : page.count) < state.total;
			state.summary.setText(summary(state, page));
			header.setUpdated(state.priceUpdatedAt > 0 ? state.priceUpdatedAt : state.updatedAt);
			renderState(state);
		});
	}

	private void renderState(TabState state)
	{
		state.bannerSlot.removeAll();
		if (state.errorTitle != null)
		{
			state.bannerSlot.add(new StateBanner(state.errorTitle, state.errorDetails, false,
				() -> refreshCurrent(true, false), theme));
		}
		if (state.expiredCacheDisplayed)
		{
			state.bannerSlot.add(new StateBanner("Showing expired cached results · refreshing",
				Collections.emptyList(), true, () -> refreshCurrent(true, false), theme));
		}
		if (state.priceUpdatedAt > 0 && System.currentTimeMillis() - state.priceUpdatedAt > 10 * 60_000L)
		{
			long minutes = (System.currentTimeMillis() - state.priceUpdatedAt) / 60_000L;
			state.bannerSlot.add(new StateBanner("Prices are " + minutes + " min old · showing last good data",
				Collections.emptyList(), true, () -> refreshCurrent(true, false), theme));
		}
		state.bannerSlot.revalidate();
		state.bannerSlot.repaint();
		if (state.items.isEmpty() && !state.loading && state.errorTitle == null)
		{
			state.results.showEmpty("No items match your filters", "Try lowering a minimum or resetting filters",
				state.filters::reset);
		}
		else if (state.items.isEmpty() && !state.loading)
		{
			state.results.showNotice("No results available", "Retry when the service is reachable",
				"Retry", () -> refreshCurrent(true, false));
		}
		else if (!state.items.isEmpty())
		{
			state.results.render(state.items, cashValue(state.filters), Collections.emptySet(), false, state.hasMore);
		}
		else if (state.loading)
		{
			state.results.showSkeletons();
		}
		if (selected == state.tab)
		{
			header.setFailed(state.failed);
			header.setLoading(state.loading);
		}
		state.results.revalidate();
		state.results.repaint();
		updateKpis();
	}

	private static String endpoint(GpPilotClient.Tab tab)
	{
		switch (tab)
		{
			case FLIPS: return "flips";
			case ALCH: return "alch";
			case FLUX: return "flux";
			default: throw new IllegalArgumentException("Tab has no result endpoint: " + tab);
		}
	}

	private String summary(TabState state, PageResponse<?> page)
	{
		if (state.tab == GpPilotClient.Tab.FLIPS)
		{
			long best = 0;
			double roi = 0;
			int count = 0;
			for (Object item : state.items)
			{
				FlipItem flip = (FlipItem) item;
				if (flip.netProfit != null) best = Math.max(best, flip.netProfit);
				if (flip.roiPercent != null) { roi += flip.roiPercent; count++; }
			}

			return state.total + " results · best " + Format.signedProfit(best) + " · avg ROI "
				+ Format.percent(count == 0 ? null : roi / count);
		}
		if (state.tab == GpPilotClient.Tab.ALCH)
		{
			String rune = page.assumptions == null || page.assumptions.natureRunePrice == null
				? "—" : Format.exactGp(page.assumptions.natureRunePrice);
			return state.total + " results · nature rune " + rune;
		}
		int dumps = 0;
		int pumps = 0;
		for (Object item : state.items)
		{
			String signal = ((FluxItem) item).signal;
			if ("dump".equalsIgnoreCase(signal)) dumps++;
			if ("pump".equalsIgnoreCase(signal)) pumps++;
		}
		return state.total + " signals · " + dumps + " dumps · " + pumps + " pumps";
	}

	private void updateAlertFilter(Integer itemId, Boolean include)
	{
		String key = include ? "includeItemIds" : "excludeItemIds";
		String opposingKey = include ? "excludeItemIds" : "includeItemIds";
		String current = include ? config.includeItemIds() : config.excludeItemIds();
		String opposing = include ? config.excludeItemIds() : config.includeItemIds();
		Set<String> ids = new LinkedHashSet<>();
		if (current != null) for (String id : current.split(",")) if (!id.trim().isEmpty()) ids.add(id.trim());
		ids.add(Integer.toString(itemId));
		while (ids.size() > 200) ids.remove(ids.iterator().next());
		Set<String> opposingIds = new LinkedHashSet<>();
		if (opposing != null) for (String id : opposing.split(",")) if (!id.trim().isEmpty()) opposingIds.add(id.trim());
		opposingIds.remove(Integer.toString(itemId));
		configManager.setConfiguration("gppilot", opposingKey, String.join(",", opposingIds));
		configManager.setConfiguration("gppilot", key, String.join(",", ids));
	}

	private void refreshBadge()
	{
		if (!config.showUnseenBadge() || unseen.isEmpty())
		{
			buttons.get(GpPilotClient.Tab.ALERTS).setBadgeText(null, false);
			return;
		}
		buttons.get(GpPilotClient.Tab.ALERTS).setBadgeText(unseen.size() > 9 ? "9+" : Integer.toString(unseen.size()), false);
	}

	private void updateSlotsBadge()
	{
		if (!config.slotShowBadge() || slotsTab.getAttentionCount() == 0)
		{
			buttons.get(GpPilotClient.Tab.SLOTS).setBadgeText(null, true);
			return;
		}
		int count = slotsTab.getAttentionCount();
		buttons.get(GpPilotClient.Tab.SLOTS).setBadgeText(count > 9 ? "9+" : Integer.toString(count), true);
	}

	private void updateKpis()
	{
		if (selected == GpPilotClient.Tab.SLOTS)
		{
			SlotTrackerService.View view = slotTrackerService.getView();
			boolean hasOffers = view.active > 0;
			kpis.setMetrics(new String[]{"Active", "Attention", "Value"},
				new String[]{hasOffers ? Integer.toString(view.active) : "—",
					hasOffers ? Integer.toString(view.attention) : "—",
					hasOffers ? Format.shortNumber(view.value) : "—"},
				new Color[]{hasOffers ? theme.PROFIT : theme.DISABLED,
					hasOffers && view.attention > 0 ? theme.LOSS : theme.DISABLED,
					hasOffers ? theme.HIGHLIGHT : theme.DISABLED});
			return;
		}
		if (selected == GpPilotClient.Tab.ALERTS)
		{
			AlertItem top = alertHistory.isEmpty() ? null : alertHistory.get(0);
			kpis.setMetrics(new String[]{"New", "Today", "Top"},
				new String[]{Integer.toString(unseen.size()), Integer.toString(alertsToday),
					top == null ? "—" : Format.signedProfit(top.budgetedProfit != null ? top.budgetedProfit : top.netProfit)},
				new Color[]{theme.HIGHLIGHT, theme.PRIMARY, theme.PROFIT});
			return;
		}
		TabState state = states.get(selected);
		long best = 0;
		double roi = 0;
		int roiCount = 0;
		if (state != null)
		{
			for (Object item : state.items)
			{
				if (item instanceof FlipItem)
				{
					FlipItem flip = (FlipItem) item;
					if (flip.netProfit != null) best = Math.max(best, flip.netProfit);
					if (flip.roiPercent != null) { roi += flip.roiPercent; roiCount++; }
				}
				else if (item instanceof AlchItem)
				{
					AlchItem alch = (AlchItem) item;
					if (alch.profitPerAlch != null) best = Math.max(best, alch.profitPerAlch);
					if (alch.roiPercent != null) { roi += alch.roiPercent; roiCount++; }
				}
				else if (item instanceof FluxItem)
				{
					FluxItem flux = (FluxItem) item;
					if (flux.priceChangePercent != null) roi += flux.priceChangePercent;
				}
			}
		}
		kpis.setMetrics(new String[]{"Best flip", "Avg ROI", "Cash"},
			new String[]{best == 0 ? "—" : Format.signedProfit(best),
				roiCount == 0 ? "—" : Format.percent(roi / roiCount),
				config.cashStack() > 0 ? Format.shortNumber(config.cashStack()) : "—"},
			new Color[]{best == 0 ? theme.DISABLED : theme.PROFIT,
				roiCount == 0 ? theme.DISABLED : theme.PRIMARY, theme.HIGHLIGHT});
	}

	private void updateAlertSummary()
	{
		if (alertsSummary != null)
		{
			alertsSummary.setText(unseen.size() + " new · " + alertsToday + " today");
		}
	}

	private static long cashValue(FilterBar filters)
	{
		Object value = filters.parameters().get("cash");
		return value instanceof Number ? ((Number) value).longValue() : 0;
	}

	private static long parseTime(String value)
	{
		if (value == null) return 0;
		try { return Instant.parse(value).toEpochMilli(); }
		catch (DateTimeParseException e) { return 0; }
	}

	private static GpPilotClient.Tab parseTab(String value)
	{
		if ("Alch".equalsIgnoreCase(value) || "High Alch".equalsIgnoreCase(value)) return GpPilotClient.Tab.ALCH;
		if ("Slots".equalsIgnoreCase(value)) return GpPilotClient.Tab.SLOTS;
		if ("Flux".equalsIgnoreCase(value)) return GpPilotClient.Tab.FLUX;
		if ("Alerts".equalsIgnoreCase(value)) return GpPilotClient.Tab.ALERTS;
		return GpPilotClient.Tab.FLIPS;
	}

	private static final class TabState
	{
		private final GpPilotClient.Tab tab;
		private final JLabel summary = new JLabel("Loading prices…");
		private final JPanel bannerSlot = new JPanel();
		private final ResultList results;
		private final List<Object> items = new ArrayList<>();
		private FilterBar filters;
		private long offset;
		private long total;
		private long lastFetched;
		private long lastManual;
		private long lastAutomaticRequest;
		private long nextRetryAt;
		private long retryAfterAt;
		private long updatedAt;
		private long priceUpdatedAt;
		private long requestGeneration;
		private boolean loading;
		private boolean failed;
		private boolean hasMore;
		private boolean validationRejected;
		private boolean expiredCacheDisplayed;
		private int failures;
		private String filterKey;
		private String errorTitle;
		private List<String> errorDetails = Collections.emptyList();

		private TabState(GpPilotClient.Tab tab, GpPilotTheme theme, ItemManager itemManager,
			ItemIconLoader iconLoader, BiConsumer<Integer, Boolean> onAlertFilter,
			BiConsumer<Integer, String> onSearchInGrandExchange)
		{
			this.tab = tab;
			this.results = new ResultList(tab, theme, itemManager, iconLoader, onAlertFilter,
				onSearchInGrandExchange);
			bannerSlot.setLayout(new javax.swing.BoxLayout(bannerSlot, javax.swing.BoxLayout.Y_AXIS));
			bannerSlot.setOpaque(false);
		}
	}
}
