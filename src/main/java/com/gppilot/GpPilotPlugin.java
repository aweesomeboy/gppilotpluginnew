package com.gppilot;

import com.gppilot.alerts.AlertService;
import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.AlertItem;
import com.gppilot.slots.SlotTrackerService;
import com.gppilot.ui.GePriceInputListener;
import com.gppilot.ui.GeRecommendationService;
import com.gppilot.ui.GeSearchSuggestion;
import com.gppilot.ui.GeSlotHighlightOverlay;
import com.gppilot.ui.GeSlotInfoOverlay;
import com.gppilot.ui.GpPilotPanel;
import com.gppilot.ui.GpPilotTheme;
import com.gppilot.ui.ItemIconLoader;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.VarClientInt;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GrandExchangeOfferChanged;
import net.runelite.api.events.VarClientIntChanged;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.input.KeyManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;
import okhttp3.OkHttpClient;

@PluginDescriptor(
	name = "GpPilot",
	description = "Live Grand Exchange flips, high alch, dump/pump radar and profit alerts from GpPilot",
	tags = {"ge", "grand exchange", "flipping", "merching", "money", "profit", "alch", "prices"}
)
public class GpPilotPlugin extends Plugin
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GpPilotPlugin.class);

	@Inject
	private Client client;
	@Inject
	private ClientToolbar clientToolbar;
	@Inject
	private KeyManager keyManager;
	@Inject
	private OverlayManager overlayManager;
	@Inject
	private ClientUI clientUI;
	@Inject
	private ClientThread clientThread;
	@Inject
	private ConfigManager configManager;
	@Inject
	private GpPilotConfig config;
	@Inject
	private ItemManager itemManager;
	@Inject
	private OkHttpClient okHttpClient;
	@Inject
	private Gson gson;
	@Inject
	private Notifier notifier;
	@Inject
	private ChatMessageManager chatMessageManager;
	@Inject
	private ScheduledExecutorService executor;

	private GpPilotClient api;
	private ItemIconLoader itemIconLoader;
	private volatile GpPilotPanel panel;
	private AlertService alertService;
	private SlotTrackerService slotTrackerService;
	private GeSlotHighlightOverlay geSlotHighlightOverlay;
	private GeSlotInfoOverlay geSlotInfoOverlay;
	private GeRecommendationService geRecommendationService;
	private GePriceInputListener gePriceInputListener;
	private GeSearchSuggestion geSearchSuggestion;
	private volatile NavigationButton navigationButton;
	private ScheduledFuture<?> panelRefresh;
	private volatile boolean loggedIn;
	private volatile boolean stopped;

	@Override
	protected void startUp()
	{
		loggedIn = client.getGameState() == GameState.LOGGED_IN;
		stopped = false;
		OkHttpClient http = okHttpClient.newBuilder()
			.connectTimeout(5, TimeUnit.SECONDS)
			.readTimeout(10, TimeUnit.SECONDS)
			.writeTimeout(10, TimeUnit.SECONDS)
			.callTimeout(15, TimeUnit.SECONDS)
			.build();
		api = new GpPilotClient(http, gson);
		itemIconLoader = new ItemIconLoader(http);
		alertService = new AlertService(api, config, executor, notifier, chatMessageManager, clientThread,
			() -> loggedIn,
			fresh -> SwingUtilities.invokeLater(() -> {
				GpPilotPanel current = panel;
				if (!stopped && current != null)
				{
					current.updateAlerts(alertService.getHistory(), fresh, alertService.getTodayCount());
				}
				if (config.manualAssistAutopilot() && fresh != null && !fresh.isEmpty())
				{
					GeSearchSuggestion suggestion = geSearchSuggestion;
					if (suggestion != null)
					{
						for (AlertItem recommendation : fresh)
						{
							if (recommendation.id != null && recommendation.name != null)
							{
								suggestion.queueRecommendation(recommendation.id, recommendation.name,
									recommendation.score);
							}
						}
					}
				}
			}));
		alertService.start();
		slotTrackerService = new SlotTrackerService(client, itemManager, config, executor, api, configManager, gson,
			notifier, chatMessageManager, clientThread, clientUI, () -> loggedIn,
			view -> {
				GpPilotPanel current = panel;
				if (!stopped && current != null) current.updateSlots(view);
			});
		slotTrackerService.start();
		gePriceInputListener = new GePriceInputListener(client, clientThread, config,
			slotTrackerService, notifier);
		keyManager.registerKeyListener(gePriceInputListener);
		geSearchSuggestion = new GeSearchSuggestion(client, clientThread, notifier, itemManager,
			slotTrackerService::getActiveOfferItemIds);
		GpPilotTheme overlayTheme = new GpPilotTheme();
		geSlotHighlightOverlay = new GeSlotHighlightOverlay(this, client, slotTrackerService, overlayTheme);
		geRecommendationService = new GeRecommendationService(api);
		geSlotInfoOverlay = new GeSlotInfoOverlay(this, client, geSlotHighlightOverlay,
			geRecommendationService, config, overlayTheme);
		overlayManager.add(geSlotHighlightOverlay);
		overlayManager.add(geSlotInfoOverlay);
		if (loggedIn)
		{
			clientThread.invoke(() -> {
				slotTrackerService.onLogin();
				if (geSearchSuggestion != null)
				{
					geSearchSuggestion.removeQueuedItems(slotTrackerService.getActiveOfferItemIds());
				}
			});
		}
		SwingUtilities.invokeLater(() -> {
			if (stopped)
			{
				return;
			}
			GpPilotPanel createdPanel = new GpPilotPanel(api, config, configManager, itemManager,
				new GpPilotTheme(), executor, slotTrackerService, itemIconLoader,
				this::selectItemForGeSearch);
			NavigationButton button = NavigationButton.builder()
				.tooltip("GpPilot")
				.icon(loadIcon())
				.priority(5)
				.panel(createdPanel)
				.build();
			panel = createdPanel;
			navigationButton = button;
			clientToolbar.addNavigation(button);
			GeSearchSuggestion suggestion = geSearchSuggestion;
			if (suggestion != null)
			{
				suggestion.setQueueStateListener(createdPanel::updateManualAssistQueue);
				createdPanel.setManualAssistQueueActions(suggestion::skipQueuedItem,
					suggestion::toggleQueuedItemPin, suggestion::setQueuePaused);
				createdPanel.updateManualAssistQueue(suggestion.getQueueState());
			}
			createdPanel.setAlertRefreshAction(alertService::checkNow);
			createdPanel.setAlertWarning(alertService.getWarning());
			createdPanel.setSlotRefreshAction(slotTrackerService::refreshNow);
			createdPanel.updateSlots(slotTrackerService.getView());
		});
		panelRefresh = executor.scheduleAtFixedRate(() -> SwingUtilities.invokeLater(() -> {
			GpPilotPanel current = panel;
			if (!stopped && current != null)
			{
				current.refreshVisibleIfOld();
			}
		}),
			60, 60, TimeUnit.SECONDS);
		log.debug("GpPilot started");
	}

	@Override
	protected void shutDown()
	{
		stopped = true;
		if (geSlotInfoOverlay != null)
		{
			overlayManager.remove(geSlotInfoOverlay);
			geSlotInfoOverlay = null;
		}
		if (geSlotHighlightOverlay != null)
		{
			overlayManager.remove(geSlotHighlightOverlay);
			geSlotHighlightOverlay = null;
		}
		if (panelRefresh != null)
		{
			panelRefresh.cancel(true);
			panelRefresh = null;
		}
		if (alertService != null)
		{
			alertService.stop();
			alertService = null;
		}
		if (slotTrackerService != null)
		{
			slotTrackerService.stop();
			slotTrackerService = null;
		}
		if (gePriceInputListener != null)
		{
			keyManager.unregisterKeyListener(gePriceInputListener);
			gePriceInputListener = null;
		}
		if (geSearchSuggestion != null)
		{
			geSearchSuggestion.close();
			geSearchSuggestion = null;
		}
		if (geRecommendationService != null)
		{
			geRecommendationService.close();
			geRecommendationService = null;
		}
		if (api != null)
		{
			api.cancelAll();
			api = null;
		}
		if (itemIconLoader != null)
		{
			itemIconLoader.cancelAll();
			itemIconLoader = null;
		}
		SwingUtilities.invokeLater(() -> {
			GpPilotPanel current = panel;
			if (current != null) current.dispose();
			panel = null;
			NavigationButton button = navigationButton;
			if (button != null) clientToolbar.removeNavigation(button);
			navigationButton = null;
		});
		log.debug("GpPilot stopped");
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		loggedIn = event.getGameState() == GameState.LOGGED_IN;
		if (slotTrackerService != null)
		{
			if (loggedIn)
			{
				slotTrackerService.onLogin();
				if (geSearchSuggestion != null)
				{
					geSearchSuggestion.removeQueuedItems(slotTrackerService.getActiveOfferItemIds());
				}
			}
			else if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
				slotTrackerService.onOffline();
		}
	}

	@Subscribe
	public void onGrandExchangeOfferChanged(GrandExchangeOfferChanged event)
	{
		if (slotTrackerService != null)
		{
			slotTrackerService.onOfferChanged(event.getSlot(), event.getOffer());
			if (geSearchSuggestion != null)
			{
				geSearchSuggestion.removeQueuedItems(slotTrackerService.getActiveOfferItemIds());
			}
		}
	}

	@Subscribe
	public void onClientTick(ClientTick event)
	{
		if (gePriceInputListener != null)
		{
			gePriceInputListener.updateInputState();
		}
		if (geSearchSuggestion != null)
		{
			geSearchSuggestion.onClientTick();
		}
	}

	@Subscribe
	public void onVarClientIntChanged(VarClientIntChanged event)
	{
		if (event.getIndex() == VarClientInt.INPUT_TYPE && geSearchSuggestion != null)
		{
			geSearchSuggestion.onInputTypeChanged(client.getVarcIntValue(VarClientInt.INPUT_TYPE));
		}
	}

	private void selectItemForGeSearch(int itemId, String itemName)
	{
		GeSearchSuggestion suggestion = geSearchSuggestion;
		if (suggestion != null)
		{
			suggestion.selectItem(itemId, itemName);
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!"gppilot".equals(event.getGroup()))
		{
			return;
		}
		if ("manualAssistAutopilot".equals(event.getKey()) && !config.manualAssistAutopilot()
			&& geSearchSuggestion != null)
		{
			geSearchSuggestion.clearQueuedRecommendations();
		}
		if (alertService != null)
		{
			alertService.reschedule(false);
		}
		if (slotTrackerService != null) slotTrackerService.onConfigChanged();
		if (panel != null)
		{
			String warning = alertService == null ? null : alertService.getWarning();
			boolean updateDefaults = "cashStack".equals(event.getKey())
				|| "membership".equals(event.getKey()) || "riskProfile".equals(event.getKey());
			SwingUtilities.invokeLater(() -> {
				if (stopped || panel == null)
				{
					return;
				}
				if (updateDefaults) panel.updateSharedConfig();
				panel.refreshForConfigChange();
				panel.setAlertWarning(warning);
			});
		}
	}

	@Provides
	GpPilotConfig provideConfig(ConfigManager manager)
	{
		return manager.getConfig(GpPilotConfig.class);
	}

	private BufferedImage loadIcon()
	{
		try
		{
			BufferedImage image = ImageUtil.loadImageResource(GpPilotPlugin.class, "icon.png");
			if (image != null)
			{
				return image;
			}
		}
		catch (RuntimeException e)
		{
			log.debug("GpPilot icon resource is unavailable; using the generated fallback", e);
		}
		BufferedImage fallback = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = fallback.createGraphics();
		try
		{
			graphics.setColor(GpPilotTheme.ACCENT);
			graphics.fillOval(1, 1, 14, 14);
			graphics.setColor(com.gppilot.ui.GpPilotTheme.PRIMARY);
			graphics.setFont(net.runelite.client.ui.FontManager.getRunescapeBoldFont().deriveFont(10f));
			graphics.drawString("G", 4, 12);
		}
		finally
		{
			graphics.dispose();
		}
		return fallback;
	}
}
