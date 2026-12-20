package com.gppilot.ui;

import com.gppilot.GpPilotConfig;
import com.gppilot.api.ApiResult;
import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.AlertItem;
import com.gppilot.api.dto.AlchItem;
import com.gppilot.api.dto.FlipItem;
import com.gppilot.api.dto.FluxItem;
import com.gppilot.api.dto.PageResponse;
import com.gppilot.api.dto.TimeArbitrageResponse;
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
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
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
	private static final String[] TAB_NAMES = {"Flips", "Alch", "Flux", "Plan", "Slots", "Alerts"};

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
	private final PlanListTab planTab;
	private final KpiStrip kpis;
	private JLabel alertsSummary;
	private JCheckBox manualAssistToggle;
	private int alertsToday;
	private Runnable alertRefresh = () -> { };
	private GpPilotClient.Tab selected = GpPilotClient.Tab.FLIPS;
	private long planLastFetched;
	private long planLastAutomaticRequest;
	private long planLastManualRequest;
	private long planRequestGeneration;
	private boolean planLoading;
	private boolean planFailed;
	private TimeArbitrageResponse planResponse;

	public GpPilotPanel(GpPilotClient api, GpPilotConfig config, ConfigManager configManager,
		ItemManager itemManager, GpPilotTheme theme, java.util.concurrent.ScheduledExecutorService executor,
		SlotTrackerService slotTrackerService, ItemIconLoader iconLoader,
		BiConsumer<Integer, String> onSearchInGrandExchange,
		Consumer<TimeArbitrageResponse.Opportunity> onPilotChange)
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
		planTab = new PlanListTab(theme, itemManager, onPilotChange);
		addHierarchyListener(event -> {
			if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing())
			{
				SwingUtilities.invokeLater(this::loadVisibleTabIfNeeded);
			}
		});
		header = new HeaderBar(theme, itemManager, () -> {
			if (selected == GpPilotClient.Tab.ALERTS) alertRefresh.run();
			else if (selected == GpPilotClient.Tab.PLAN) refreshPlans(true);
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
		if (selected == GpPilotClient.Tab.PLAN)
		{
			if (!config.autoRefresh() && planLastFetched > 0) return;
			long now = System.currentTimeMillis();
			long wait = Math.max(config.refreshMinutes() * 60_000L, FRESHNESS_MILLIS);
			if (!planLoading && now - planLastAutomaticRequest >= FRESHNESS_MILLIS
				&& (planLastFetched == 0 || now - planLastFetched >= wait))
			{
				planLastAutomaticRequest = now;
				refreshPlans(false);
			}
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
		if (isShowing() && selected == GpPilotClient.Tab.PLAN)
		{
			if (planLastFetched == 0) refreshPlans(false);
		}
		else if (isShowing() && selected != GpPilotClient.Tab.ALERTS && selected != GpPilotClient.Tab.SLOTS)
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
		api.cancel(GpPilotClient.Tab.PLAN);
		planTab.clearPilot();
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
			if (tab == GpPilotClient.Tab.PLAN)
			{
				continue;
			}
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
		tabPages.add(planTab, GpPilotClient.Tab.PLAN.name());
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
			entry.getValue().setSelectedTab(entry.getKey() == tab
				|| entry.getKey() == GpPilotClient.Tab.FLUX && tab == GpPilotClient.Tab.PLAN);
		}
		if (persist)
		{
			configManager.setConfiguration("gppilot", "lastTab", TAB_NAMES[tab.ordinal()]);
		}
		if (tab == GpPilotClient.Tab.ALERTS)
		{
			toolbarSlot.removeAll();
			JPanel alertToolbar = new JPanel(new BorderLayout());
			alertToolbar.setOpaque(false);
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
			manualAssistToggle.addActionListener(event -> configManager.setConfiguration("gppilot",
				"manualAssistAutopilot", manualAssistToggle.isSelected()));
			alertStatus.add(manualAssistToggle);
			alertToolbar.add(alertStatus, BorderLayout.WEST);
			JButton markRead = new JButton("Mark all read");
			markRead.setFont(theme.smallFont);
			markRead.setMargin(new Insets(0, 1, 0, 1));
			markRead.setForeground(theme.ACCENT);
			markRead.setContentAreaFilled(false);
			markRead.setBorderPainted(false);
			markRead.addActionListener(event -> clearUnseenAlerts());
			alertToolbar.add(markRead, BorderLayout.EAST);
			toolbarSlot.add(alertToolbar, BorderLayout.CENTER);
			clearUnseenAlerts();
			alertsTab.setEnabled(alertsEnabled());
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
		else if (tab == GpPilotClient.Tab.PLAN)
		{
			toolbarSlot.removeAll();
			toolbarSlot.add(buildFluxCategoryToolbar(true), BorderLayout.CENTER);
			header.setLoading(planLoading);
			if (planLastFetched > 0)
			{
				long updated = planResponse == null ? 0 : parseTime(planResponse.generatedAt);
				header.setUpdated(updated > 0 ? updated : planLastFetched);
				header.setFailed(planFailed);
			}
			if ((persist || isShowing()) && (planLastFetched == 0
				|| config.autoRefresh() && System.currentTimeMillis() - planLastFetched >= FRESHNESS_MILLIS))
			{
				refreshPlans(false);
			}
		}
		else
		{
			toolbarSlot.removeAll();
			TabState state = states.get(tab);
			if (tab == GpPilotClient.Tab.FLUX)
			{
				JPanel bar = new JPanel(new BorderLayout(0, 2));
				bar.setOpaque(false);
				bar.add(buildFluxCategoryToolbar(false), BorderLayout.NORTH);
				JPanel filterAndSummary = new JPanel(new BorderLayout(0, 2));
				filterAndSummary.setOpaque(false);
				filterAndSummary.add(state.filters, BorderLayout.NORTH);
				filterAndSummary.add(state.summary, BorderLayout.SOUTH);
				bar.add(filterAndSummary, BorderLayout.CENTER);
				toolbarSlot.add(bar, BorderLayout.CENTER);
			}
			else
			{
				JPanel bar = new JPanel(new BorderLayout(0, 2));
				bar.setOpaque(false);
				bar.add(state.filters, BorderLayout.NORTH);
				bar.add(state.summary, BorderLayout.SOUTH);
				toolbarSlot.add(bar, BorderLayout.CENTER);
			}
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
		if (tab != GpPilotClient.Tab.ALERTS && tab != GpPilotClient.Tab.SLOTS
			&& tab != GpPilotClient.Tab.PLAN)
			header.setLoading(states.get(tab).loading);
		toolbarSlot.revalidate();
		toolbarSlot.repaint();
		updateKpis();
	}

	private boolean alertsEnabled()
	{
		return config.enableAlerts() || config.manualAssistAutopilot();
	}

	private JPanel buildFluxCategoryToolbar(boolean planSelected)
	{
		JPanel category = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 0));
		category.setOpaque(false);

		JButton flux = new JButton("Flux");
		JButton plan = new JButton("Plan");
		for (JButton button : new JButton[]{flux, plan})
		{
			button.setFont(theme.smallFont);
			button.setMargin(new Insets(0, 4, 0, 4));
			button.setContentAreaFilled(false);
			button.setBorderPainted(false);
		}
		flux.setForeground(planSelected ? theme.SECONDARY : theme.ACCENT);
		plan.setForeground(planSelected ? theme.ACCENT : theme.SECONDARY);
		flux.setToolTipText("Flux price movement opportunities");
		plan.setToolTipText("Public arbitrage plans");
		flux.addActionListener(event -> selectTab(GpPilotClient.Tab.FLUX, true));
		plan.addActionListener(event -> selectTab(GpPilotClient.Tab.PLAN, true));
		category.add(flux);
		category.add(plan);
		return category;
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
		if (selected == GpPilotClient.Tab.PLAN)
		{
			refreshPlans(manual);
			return;
		}
		TabState state = states.get(selected);
		GpPilotClient.Tab tab = selected;
		String endpoint = endpoint(tab);
		Map<String, Object> parameters = state.filters.parameters();
		parameters.put("limit", PAGE_SIZE);
		String filterKey = api.buildUrl(endpoint, parameters).toString();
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
				api.fetchPage(GpPilotClient.Tab.FLIPS, "flips", parameters, FlipItem.class,
					result -> handleResult(state, append, filterKey, requestGeneration, result));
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

	private void refreshPlans(boolean manual)
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(() -> refreshPlans(manual));
			return;
		}
		long now = System.currentTimeMillis();
		if (planLoading || manual && now - planLastManualRequest < 5_000L)
		{
			return;
		}
		if (manual) planLastManualRequest = now;
		planLoading = true;
		long requestGeneration = ++planRequestGeneration;
		planTab.setLoading(true, itemManager);
		if (selected == GpPilotClient.Tab.PLAN) header.setLoading(true);
		api.fetchTimeArbitrage(result -> SwingUtilities.invokeLater(() -> handlePlanResult(requestGeneration, result)));
	}

	private void handlePlanResult(long requestGeneration, ApiResult<TimeArbitrageResponse> result)
	{
		if (requestGeneration != planRequestGeneration)
		{
			return;
		}
		if (!result.isStaleCache())
		{
			planLoading = false;
		}
		if (!result.isSuccess() || result.getValue() == null || result.getValue().items == null)
		{
			planFailed = true;
			String title = result.getKind() == ApiResult.Kind.NETWORK_ERROR
				? "Public arbitrage feed is unavailable" : "Could not load arbitrage opportunities";
			List<String> details = result.getDetails();
			if (result.getError() != null && result.getError().getMessage() != null)
			{
				details = Collections.singletonList(result.getError().getMessage());
			}
			planTab.setError(title, details, itemManager, () -> refreshPlans(true));
			if (!result.isStaleCache() && selected == GpPilotClient.Tab.PLAN)
			{
				header.setFailed(true);
				header.setLoading(false);
			}
			return;
		}
		planResponse = result.getValue();
		planFailed = false;
		if (!result.isStaleCache()) planLastFetched = System.currentTimeMillis();
		planTab.setResponse(planResponse, result.isStaleCache(), itemManager, () -> refreshPlans(true));
		long updated = parseTime(planResponse.generatedAt);
		if (updated == 0) updated = parseTime(planResponse.priceUpdatedAt);
		if (selected == GpPilotClient.Tab.PLAN)
		{
			if (updated > 0) header.setUpdated(updated);
			header.setFailed(planFailed);
			header.setLoading(planLoading);
		}
		updateKpis();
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
		if (selected == GpPilotClient.Tab.PLAN)
		{
			TimeArbitrageResponse.Opportunity top = planTab.getTopOpportunity();
			Long net = top == null ? null : top.expectedNetGp != null ? top.expectedNetGp : top.avgNetGp;
			kpis.setMetrics(new String[]{"Opportunities", "Top net", "Pilot"},
				new String[]{Integer.toString(planTab.getOpportunityCount()),
					net == null ? "—" : Format.signedProfit(net), planTab.isPilotActive() ? "Active" : "Off"},
				new Color[]{planTab.getOpportunityCount() == 0 ? theme.DISABLED : theme.HIGHLIGHT,
					net == null ? theme.DISABLED : net >= 0 ? theme.PROFIT : theme.LOSS,
					planTab.isPilotActive() ? theme.ACCENT : theme.DISABLED});
			return;
		}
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
		if ("Plan".equalsIgnoreCase(value)) return GpPilotClient.Tab.PLAN;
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
