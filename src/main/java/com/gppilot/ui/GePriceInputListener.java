package com.gppilot.ui;

import com.gppilot.GpPilotConfig;
import com.gppilot.api.dto.PriceItem;
import com.gppilot.api.dto.TimeArbitrageResponse;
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
	private volatile InputContext currentInput;
	private volatile PilotPlan pilotPlan;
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

	public void setPilotPlan(TimeArbitrageResponse.Opportunity opportunity)
	{
		pilotPlan = opportunity == null || opportunity.id == null || opportunity.id <= 0
			? null : new PilotPlan(opportunity.id, opportunity.name,
				positiveValue(opportunity.expectedBuyGp), positiveValue(opportunity.expectedSellGp));
	}

	public void updateInputState()
	{
		PilotPlan activePlan = pilotPlan;
		if ((!config.slotTrackerEnabled() && activePlan == null)
			|| client.getGameState() != GameState.LOGGED_IN)
		{
			currentInput = null;
			return;
		}

		Widget setup = client.getWidget(InterfaceID.GeOffers.SETUP);
		Widget input = client.getWidget(InterfaceID.Chatbox.MES_TEXT2);
		if (setup == null || setup.isHidden() || input == null || input.isHidden())
		{
			currentInput = null;
			return;
		}

		InputType inputType = inputTypeFor(input);
		if (inputType == null)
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

		if (inputType == InputType.QUANTITY && offerType != 0)
		{
			currentInput = null;
			return;
		}

		PriceItem quote = null;
		if (config.slotTrackerEnabled())
		{
			slotTrackerService.setSetupItemId(itemId);
			quote = slotTrackerService.getPrice(itemId);
		}
		boolean pilotMismatch = activePlan != null && activePlan.itemId != itemId;
		long value;
		if (activePlan != null)
		{
			value = pilotMismatch ? 0 : inputType == InputType.PRICE
				? pilotPriceForSetup(activePlan, offerType == 1)
				: quantityForSetup(quote, offerType == 1);
		}
		else
		{
			value = inputType == InputType.PRICE
				? priceForSetup(quote, offerType == 1)
				: quantityForSetup(quote, offerType == 1);
		}
		currentInput = new InputContext(itemId, offerType, inputType, value, activePlan, pilotMismatch);
	}

	@Override
	public void keyPressed(KeyEvent event)
	{
		InputContext selected = currentInput;
		Keybind hotkey = config.slotPriceHotkey();
		if (selected == null || !handlesHotkeyInput(config.slotTrackerEnabled(),
			selected.pilotPlan != null, selected.inputType)
			|| selected.pilotPlan != pilotPlan || hotkey == null || !hotkey.matches(event))
		{
			return;
		}

		consumeNextTyped = true;
		event.consume();
		if (selected.pilotMismatch)
		{
			notifier.notify("GpPilot: active plan is for " + selected.pilotPlan.name
				+ "; select that item in the Grand Exchange");
			return;
		}
		if (selected.value <= 0)
		{
			notifier.notify(selected.pilotPlan != null && selected.inputType == InputType.PRICE
				? "GpPilot: this plan has no expected " + (selected.offerType == 1 ? "sell" : "buy") + " price"
				: selected.inputType == InputType.PRICE
				? "GpPilot: waiting for a market price for this item"
				: "GpPilot: waiting for the buy limit for this item");
			return;
		}

		clientThread.invokeLater(() -> fillIfStillInPrompt(selected));
	}

	static boolean handlesHotkeyInput(boolean trackerEnabled, boolean pilotEnabled, InputType inputType)
	{
		return trackerEnabled || pilotEnabled && inputType == InputType.PRICE;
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

	static long quantityForSetup(PriceItem quote, boolean isSell)
	{
		if (quote == null || isSell || quote.buyLimit4h == null || quote.buyLimit4h <= 0)
		{
			return 0;
		}
		return quote.buyLimit4h;
	}

	static long pilotPriceForSetup(TimeArbitrageResponse.Opportunity opportunity, boolean isSell)
	{
		if (opportunity == null)
		{
			return 0;
		}
		Double price = isSell ? opportunity.expectedSellGp : opportunity.expectedBuyGp;
		return positiveValue(price);
	}

	private static long pilotPriceForSetup(PilotPlan plan, boolean isSell)
	{
		return isSell ? plan.expectedSellGp : plan.expectedBuyGp;
	}

	private static long positiveValue(Double value)
	{
		return value == null || !Double.isFinite(value) || value <= 0 ? 0 : value.longValue();
	}

	private void fillIfStillInPrompt(InputContext selected)
	{
		InputContext latest = currentInput;
		Widget setup = client.getWidget(InterfaceID.GeOffers.SETUP);
		Widget input = client.getWidget(InterfaceID.Chatbox.MES_TEXT2);
		if (latest == null || latest.itemId != selected.itemId || latest.offerType != selected.offerType
			|| latest.inputType != selected.inputType
			|| latest.pilotPlan != selected.pilotPlan
			|| setup == null || setup.isHidden() || input == null || input.isHidden()
			|| !chatboxPromptHas(input, selected.inputType)
			|| client.getVarpValue(VarPlayerID.TRADINGPOST_SEARCH) != selected.itemId
			|| client.getVarbitValue(VarbitID.GE_NEWOFFER_TYPE) != selected.offerType)
		{
			return;
		}

		if (latest.value <= 0)
		{
			notifier.notify(selected.pilotPlan != null && selected.inputType == InputType.PRICE
				? "GpPilot: this plan has no expected " + (selected.offerType == 1 ? "sell" : "buy") + " price"
				: selected.inputType == InputType.PRICE
				? "GpPilot: waiting for a market price for this item"
				: "GpPilot: waiting for the buy limit for this item");
			return;
		}

		String value = Long.toString(latest.value);
		input.setText(value + "*");
		client.setVarcStrValue(VarClientID.MESLAYERINPUT, value);
		log.debug("Filled GE {} input for item {} from {}",
			selected.inputType.name().toLowerCase(Locale.ROOT), selected.itemId,
			selected.pilotPlan == null ? "market data" : "the active plan");
	}

	private static InputType inputTypeFor(Widget input)
	{
		if (chatboxPromptHas(input, InputType.PRICE))
		{
			return InputType.PRICE;
		}
		return chatboxPromptHas(input, InputType.QUANTITY) ? InputType.QUANTITY : null;
	}

	private static boolean chatboxPromptHas(Widget input, InputType inputType)
	{
		Widget parent = input.getParent();
		for (int depth = 0; depth < 2 && parent != null; depth++, parent = parent.getParent())
		{
			Set<Widget> visited = Collections.newSetFromMap(new IdentityHashMap<>());
			if (widgetTreeHasText(parent, inputType, 0, visited))
			{
				return true;
			}
		}
		return false;
	}

	private static boolean widgetTreeHasText(Widget widget, InputType inputType, int depth, Set<Widget> visited)
	{
		if (widget == null || widget.isHidden() || depth > 5 || !visited.add(widget))
		{
			return false;
		}
		if (inputType.matchesPromptText(widget.getText()))
		{
			return true;
		}
		return childrenHaveText(widget.getDynamicChildren(), inputType, depth, visited)
			|| childrenHaveText(widget.getStaticChildren(), inputType, depth, visited)
			|| childrenHaveText(widget.getNestedChildren(), inputType, depth, visited);
	}

	private static boolean childrenHaveText(Widget[] children, InputType inputType, int depth, Set<Widget> visited)
	{
		if (children == null)
		{
			return false;
		}
		for (Widget child : children)
		{
			if (widgetTreeHasText(child, inputType, depth + 1, visited))
			{
				return true;
			}
		}
		return false;
	}

	enum InputType
	{
		PRICE("price"),
		QUANTITY("quantity", "how many");

		private final String[] promptTerms;

		InputType(String... promptTerms)
		{
			this.promptTerms = promptTerms;
		}

		boolean matchesPromptText(String text)
		{
			if (text == null)
			{
				return false;
			}
			String normalized = text.toLowerCase(Locale.ROOT);
			for (String promptTerm : promptTerms)
			{
				if (normalized.contains(promptTerm))
				{
					return true;
				}
			}
			return false;
		}
	}

	private static final class InputContext
	{
		private final int itemId;
		private final int offerType;
		private final InputType inputType;
		private final long value;
		private final PilotPlan pilotPlan;
		private final boolean pilotMismatch;

		private InputContext(int itemId, int offerType, InputType inputType, long value,
			PilotPlan pilotPlan, boolean pilotMismatch)
		{
			this.itemId = itemId;
			this.offerType = offerType;
			this.inputType = inputType;
			this.value = value;
			this.pilotPlan = pilotPlan;
			this.pilotMismatch = pilotMismatch;
		}
	}

	private static final class PilotPlan
	{
		private final int itemId;
		private final String name;
		private final long expectedBuyGp;
		private final long expectedSellGp;

		private PilotPlan(int itemId, String name, long expectedBuyGp, long expectedSellGp)
		{
			this.itemId = itemId;
			this.name = name == null || name.trim().isEmpty() ? "selected item" : name;
			this.expectedBuyGp = expectedBuyGp;
			this.expectedSellGp = expectedSellGp;
		}
	}
}
