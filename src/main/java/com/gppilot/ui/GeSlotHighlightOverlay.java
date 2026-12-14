package com.gppilot.ui;

import com.gppilot.GpPilotPlugin;
import com.gppilot.api.dto.PriceItem;
import com.gppilot.slots.SlotCostBasisLedger;
import com.gppilot.slots.SlotTrackerService;
import com.gppilot.slots.SlotTrackerService.SlotDisplay;
import com.gppilot.slots.SlotTrackerService.View;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Point;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;

public final class GeSlotHighlightOverlay extends Overlay
{
	private static final int[] SLOT_WIDGETS = {
		InterfaceID.GeOffers.INDEX_0,
		InterfaceID.GeOffers.INDEX_1,
		InterfaceID.GeOffers.INDEX_2,
		InterfaceID.GeOffers.INDEX_3,
		InterfaceID.GeOffers.INDEX_4,
		InterfaceID.GeOffers.INDEX_5,
		InterfaceID.GeOffers.INDEX_6,
		InterfaceID.GeOffers.INDEX_7
	};

	private final Client client;
	private final SlotTrackerService slotTrackerService;
	private final GpPilotTheme theme;
	private int cachedGameCycle = Integer.MIN_VALUE;
	private boolean geOpen;
	private SlotDisplay hoveredSlot;
	private int lastHoveredSlotIndex = -1;
	private int setupItemNameId = -1;
	private String setupItemName;
	private View currentView;
	private List<SlotBounds> slotBounds = Collections.emptyList();
	private Rectangle geFrameBounds = new Rectangle();

	public GeSlotHighlightOverlay(GpPilotPlugin plugin, Client client,
		SlotTrackerService slotTrackerService, GpPilotTheme theme)
	{
		super(plugin);
		this.client = client;
		this.slotTrackerService = slotTrackerService;
		this.theme = theme;
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setPriority(PRIORITY_MED);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		refreshState();
		if (!geOpen)
		{
			return null;
		}

		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			// RuneLite translates overlay graphics to this overlay's origin; widget bounds are canvas-relative.
			Rectangle overlayBounds = getBounds();
			g.translate(-overlayBounds.x, -overlayBounds.y);
			for (SlotBounds slot : slotBounds)
			{
				if (slot.display.offer == null)
				{
					continue;
				}

				Color status = theme.slotOverlayColor(slot.display.status, slot.display.offer.isBuy);
				Rectangle bounds = slot.bounds;
				g.setColor(withAlpha(status, 28));
				g.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, 5, 5);
				g.setColor(withAlpha(status, 190));
				g.setStroke(new BasicStroke(1.5f));
				g.drawRoundRect(bounds.x, bounds.y, bounds.width - 1, bounds.height - 1, 5, 5);
			}
		}
		finally
		{
			g.dispose();
		}
		return null;
	}

	void refreshState()
	{
		int gameCycle = client.getGameCycle();
		if (gameCycle == cachedGameCycle)
		{
			return;
		}
		cachedGameCycle = gameCycle;
		geOpen = false;
		hoveredSlot = null;
		slotBounds = Collections.emptyList();
		geFrameBounds = new Rectangle();
		currentView = slotTrackerService.getView();
		if (client.getGameState() != GameState.LOGGED_IN || !currentView.enabled)
		{
			lastHoveredSlotIndex = -1;
			return;
		}

		Widget root = client.getWidget(InterfaceID.GeOffers.UNIVERSE);
		Widget frame = client.getWidget(InterfaceID.GeOffers.FRAME);
		if (root == null || root.isHidden() || frame == null || frame.isHidden())
		{
			lastHoveredSlotIndex = -1;
			return;
		}
		Rectangle frameBounds = frame.getBounds();
		if (frameBounds == null || frameBounds.width <= 0 || frameBounds.height <= 0)
		{
			lastHoveredSlotIndex = -1;
			return;
		}

		geFrameBounds = new Rectangle(frameBounds);
		geOpen = true;
		Point mouse = client.getMouseCanvasPosition();
		List<SlotBounds> visible = new ArrayList<>(currentView.slots.size());
		for (SlotDisplay display : currentView.slots)
		{
			if (display.slot < 0 || display.slot >= SLOT_WIDGETS.length)
			{
				continue;
			}
			Widget widget = client.getWidget(SLOT_WIDGETS[display.slot]);
			if (widget == null || widget.isHidden())
			{
				continue;
			}
			Rectangle widgetBounds = widget.getBounds();
			if (widgetBounds == null || widgetBounds.width <= 0 || widgetBounds.height <= 0)
			{
				continue;
			}
			Rectangle bounds = slotBoundsInFrame(widgetBounds, frameBounds, display.slot);
			if (bounds.width <= 0 || bounds.height <= 0)
			{
				continue;
			}
			visible.add(new SlotBounds(display, bounds));
			if (mouse != null && bounds.contains(mouse.getX(), mouse.getY()))
			{
				lastHoveredSlotIndex = updatePinnedSlotIndex(
					lastHoveredSlotIndex, display.slot, display.offer != null);
				if (display.offer != null)
				{
					hoveredSlot = display;
				}
			}
		}
		slotBounds = Collections.unmodifiableList(visible);
	}

	boolean isGeOpen()
	{
		refreshState();
		return geOpen;
	}

	Rectangle getGeFrameBounds()
	{
		refreshState();
		return geOpen ? new Rectangle(geFrameBounds) : null;
	}

	SlotDisplay getHoveredSlot()
	{
		refreshState();
		if (hoveredSlot != null)
		{
			return hoveredSlot;
		}
		if (!geOpen || lastHoveredSlotIndex < 0 || currentView == null)
		{
			return null;
		}
		for (SlotDisplay display : currentView.slots)
		{
			if (display.slot == lastHoveredSlotIndex)
			{
				if (display.offer != null)
				{
					return display;
				}
				lastHoveredSlotIndex = -1;
				break;
			}
		}
		return null;
	}

	SetupDisplay getSetupDisplay()
	{
		View view = slotTrackerService.getView();
		Widget root = client.getWidget(InterfaceID.GeOffers.UNIVERSE);
		Widget setup = client.getWidget(InterfaceID.GeOffers.SETUP);
		if (!view.enabled || client.getGameState() != GameState.LOGGED_IN
			|| root == null || root.isHidden() || setup == null || setup.isHidden())
		{
			clearSetupSelection();
			return null;
		}

		String side = setupSide(client.getVarbitValue(VarbitID.GE_NEWOFFER_TYPE));
		if (side == null)
		{
			clearSetupSelection();
			return null;
		}

		int itemId = resolveSetupItemId(getHoveredSearchResultItemId(),
			client.getVarpValue(VarPlayerID.TRADINGPOST_SEARCH));
		if (itemId <= 0)
		{
			clearSetupSelection();
			return null;
		}

		slotTrackerService.setSetupItemId(itemId);
		PriceItem price = slotTrackerService.getPrice(itemId);
		long setupPrice = client.getVarpLongValue(VarPlayerID.GE_NEWOFFER_PRICE);
		SlotCostBasisLedger.CostBasis costBasis = slotTrackerService.getCostBasis(itemId);
		if (setupItemNameId != itemId || price != null && price.name != null
			&& !price.name.trim().isEmpty() && !price.name.equals(setupItemName))
		{
			setupItemNameId = itemId;
			setupItemName = slotTrackerService.getItemName(itemId, price);
		}
		return new SetupDisplay(itemId, setupItemName, price, side, setupPrice, costBasis);
	}

	private int getHoveredSearchResultItemId()
	{
		Widget results = client.getWidget(InterfaceID.Chatbox.MES_LAYER_SCROLLCONTENTS);
		Point mouse = client.getMouseCanvasPosition();
		if (results == null || results.isHidden() || mouse == null)
		{
			return -1;
		}

		Widget[] children = results.getDynamicChildren();
		if (children == null || children.length < 3)
		{
			return -1;
		}

		int resultCount = children.length / 3;
		int[] itemIds = new int[resultCount];
		Rectangle[] resultBounds = new Rectangle[resultCount];
		for (int i = 0; i < resultCount; i++)
		{
			Rectangle bounds = null;
			for (int childIndex = i * 3; childIndex < i * 3 + 3; childIndex++)
			{
				Widget child = children[childIndex];
				if (child == null || child.isHidden())
				{
					continue;
				}
				if (itemIds[i] <= 0 && child.getItemId() > 0)
				{
					itemIds[i] = child.getItemId();
				}
				Rectangle childBounds = child.getBounds();
				if (childBounds != null && childBounds.width > 0 && childBounds.height > 0)
				{
					bounds = bounds == null ? new Rectangle(childBounds) : bounds.union(childBounds);
				}
			}
			resultBounds[i] = bounds;
		}

		return hoveredSearchResultItemId(mouse, itemIds, resultBounds);
	}

	static int resolveSetupItemId(int hoveredItemId, int selectedItemId)
	{
		return hoveredItemId > 0 ? hoveredItemId : selectedItemId;
	}

	static int hoveredSearchResultItemId(Point mouse, int[] itemIds, Rectangle[] resultBounds)
	{
		if (mouse == null || itemIds == null || resultBounds == null)
		{
			return -1;
		}

		int resultCount = Math.min(itemIds.length, resultBounds.length);
		for (int i = 0; i < resultCount; i++)
		{
			if (itemIds[i] > 0 && resultBounds[i] != null
				&& resultBounds[i].contains(mouse.getX(), mouse.getY()))
			{
				return itemIds[i];
			}
		}
		return -1;
	}

	static String setupSide(int offerType)
	{
		if (offerType == 0) return "BUY";
		if (offerType == 1) return "SELL";
		return null;
	}

	private void clearSetupSelection()
	{
		slotTrackerService.setSetupItemId(-1);
		setupItemNameId = -1;
		setupItemName = null;
	}

	View getCurrentView()
	{
		refreshState();
		return currentView;
	}

	private static Color withAlpha(Color color, int alpha)
	{
		return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
	}

	static Rectangle clipToGeWindow(Rectangle slot, Rectangle geWindow)
	{
		Rectangle intersection = slot.intersection(geWindow);
		return intersection.width <= 0 || intersection.height <= 0 ? new Rectangle() : intersection;
	}

	static Rectangle slotBoundsInFrame(Rectangle widgetBounds, Rectangle frameBounds, int slot)
	{
		if (slot < 0 || slot >= SLOT_WIDGETS.length || frameBounds.width <= 0 || frameBounds.height <= 0)
		{
			return new Rectangle();
		}

		boolean topRow = slot < 4;
		double yOffset = topRow ? 0.225 : 0.60;
		double rowHeight = topRow ? 0.355 : 0.39;
		Rectangle rowBounds = new Rectangle(
			widgetBounds.x,
			frameBounds.y + (int) Math.round(frameBounds.height * yOffset),
			widgetBounds.width,
			(int) Math.round(frameBounds.height * rowHeight));
		return clipToGeWindow(rowBounds, frameBounds);
	}

	static int updatePinnedSlotIndex(int pinnedSlotIndex, int hoveredSlotIndex, boolean offerPresent)
	{
		if (hoveredSlotIndex < 0)
		{
			return pinnedSlotIndex;
		}
		return offerPresent ? hoveredSlotIndex : -1;
	}

	private static final class SlotBounds
	{
		private final SlotDisplay display;
		private final Rectangle bounds;

		private SlotBounds(SlotDisplay display, Rectangle bounds)
		{
			this.display = display;
			this.bounds = new Rectangle(bounds);
		}
	}

	static final class SetupDisplay
	{
		final int itemId;
		final String itemName;
		final PriceItem price;
		final String side;
		final long setupPrice;
		final SlotCostBasisLedger.CostBasis costBasis;

		SetupDisplay(int itemId, String itemName, PriceItem price, String side, long setupPrice,
			SlotCostBasisLedger.CostBasis costBasis)
		{
			this.itemId = itemId;
			this.itemName = itemName;
			this.price = price;
			this.side = side;
			this.setupPrice = setupPrice;
			this.costBasis = costBasis;
		}
	}
}
