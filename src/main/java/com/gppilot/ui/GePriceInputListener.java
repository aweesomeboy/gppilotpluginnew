package com.gppilot.ui;

import com.gppilot.GpPilotConfig;
import com.gppilot.api.dto.PriceItem;
import com.gppilot.slots.SlotTrackerService;
import java.awt.event.KeyEvent;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.Keybind;
import net.runelite.client.input.KeyListener;

public final class GePriceInputListener implements KeyListener
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GePriceInputListener.class);

	private final Client client;
	private final ClientThread clientThread;
	private final GpPilotConfig config;
	private final SlotTrackerService slotTrackerService;
	private final Notifier notifier;
	private volatile PriceInputContext currentInput;
	private volatile boolean consumeNextTyped;

	public GePriceInputListener(Client client, ClientThread clientThread, GpPilotConfig config,
		SlotTrackerService slotTrackerService, Notifier notifier)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.config = config;
		this.slotTrackerService = slotTrackerService;
		this.notifier = notifier;
	}

	public void updateInputState()
	{
		if (!config.slotTrackerEnabled() || client.getGameState() != GameState.LOGGED_IN)
		{
			currentInput = null;
			return;
		}

		Widget setup = client.getWidget(InterfaceID.GeOffers.SETUP);
		Widget input = client.getWidget(InterfaceID.Chatbox.MES_TEXT2);
		if (setup == null || setup.isHidden() || input == null || input.isHidden()
			|| !chatboxPromptHas(input, "price"))
		{
			currentInput = null;
			return;
		}

		int itemId = client.getVarpValue(VarPlayerID.TRADINGPOST_SEARCH);
		int offerType = client.getVarbitValue(VarbitID.GE_NEWOFFER_TYPE);
		if (itemId <= 0 || (offerType != 0 && offerType != 1))
		{
			currentInput = null;
			return;
		}

		slotTrackerService.setSetupItemId(itemId);
		PriceItem quote = slotTrackerService.getPrice(itemId);
		long price = priceForSetup(quote, offerType == 1);
		currentInput = new PriceInputContext(itemId, offerType, price);
	}

	@Override
	public void keyPressed(KeyEvent event)
	{
		PriceInputContext selected = currentInput;
		Keybind hotkey = config.slotPriceHotkey();
		if (selected == null || !config.slotTrackerEnabled() || hotkey == null || !hotkey.matches(event))
		{
			return;
		}

		consumeNextTyped = true;
		event.consume();
		if (selected.price <= 0)
		{
			notifier.notify("GpPilot: waiting for a market price for this item");
			return;
		}

		clientThread.invokeLater(() -> fillIfStillInPricePrompt(selected));
	}

	@Override
	public void keyTyped(KeyEvent event)
	{
		if (consumeNextTyped)
		{
			consumeNextTyped = false;
			event.consume();
		}
	}

	@Override
	public void keyReleased(KeyEvent event)
	{
		consumeNextTyped = false;
	}

	static long priceForSetup(PriceItem quote, boolean isSell)
	{
		if (quote == null)
		{
			return 0;
		}
		Long price = isSell ? quote.instantBuyPrice : quote.instantSellPrice;
		return price == null || price <= 0 ? 0 : price;
	}

	private void fillIfStillInPricePrompt(PriceInputContext selected)
	{
		PriceInputContext latest = currentInput;
		Widget setup = client.getWidget(InterfaceID.GeOffers.SETUP);
		Widget input = client.getWidget(InterfaceID.Chatbox.MES_TEXT2);
		if (latest == null || latest.itemId != selected.itemId || latest.offerType != selected.offerType
			|| setup == null || setup.isHidden() || input == null || input.isHidden()
			|| !chatboxPromptHas(input, "price")
			|| client.getVarpValue(VarPlayerID.TRADINGPOST_SEARCH) != selected.itemId
			|| client.getVarbitValue(VarbitID.GE_NEWOFFER_TYPE) != selected.offerType)
		{
			return;
		}

		String value = Long.toString(selected.price);
		input.setText(value + "*");
		client.setVarcStrValue(VarClientID.MESLAYERINPUT, value);
		log.debug("Filled GE price input for item {} from the latest market quote", selected.itemId);
	}

	private static boolean chatboxPromptHas(Widget input, String text)
	{
		Widget parent = input.getParent();
		for (int depth = 0; depth < 2 && parent != null; depth++, parent = parent.getParent())
		{
			Set<Widget> visited = Collections.newSetFromMap(new IdentityHashMap<>());
			if (widgetTreeHasText(parent, text, 0, visited))
			{
				return true;
			}
		}
		return false;
	}

	private static boolean widgetTreeHasText(Widget widget, String needle, int depth, Set<Widget> visited)
	{
		if (widget == null || widget.isHidden() || depth > 5 || !visited.add(widget))
		{
			return false;
		}
		String text = widget.getText();
		if (text != null && text.toLowerCase(Locale.ROOT).contains(needle))
		{
			return true;
		}
		return childrenHaveText(widget.getDynamicChildren(), needle, depth, visited)
			|| childrenHaveText(widget.getStaticChildren(), needle, depth, visited)
			|| childrenHaveText(widget.getNestedChildren(), needle, depth, visited);
	}

	private static boolean childrenHaveText(Widget[] children, String needle, int depth, Set<Widget> visited)
	{
		if (children == null)
		{
			return false;
		}
		for (Widget child : children)
		{
			if (widgetTreeHasText(child, needle, depth + 1, visited))
			{
				return true;
			}
		}
		return false;
	}

	private static final class PriceInputContext
	{
		private final int itemId;
		private final int offerType;
		private final long price;

		private PriceInputContext(int itemId, int offerType, long price)
		{
			this.itemId = itemId;
			this.offerType = offerType;
			this.price = price;
		}
	}
}
