package com.gppilot.ui;

import com.gppilot.GpPilotConfig;
import com.gppilot.GpPilotPlugin;
import com.gppilot.slots.SlotTrackerService;
import com.gppilot.slots.SlotTrackerService.SlotDisplay;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.List;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

public final class GeSlotInfoOverlay extends OverlayPanel
{
	private final GeSlotHighlightOverlay slotOverlay;
	private final GpPilotConfig config;
	private final GpPilotTheme theme;

	public GeSlotInfoOverlay(GpPilotPlugin plugin, GeSlotHighlightOverlay slotOverlay,
		GpPilotConfig config, GpPilotTheme theme)
	{
		super(plugin);
		this.slotOverlay = slotOverlay;
		this.config = config;
		this.theme = theme;
		setPosition(OverlayPosition.TOP_LEFT);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setPriority(PRIORITY_HIGH);
		setResizable(false);
		panelComponent.setBackgroundColor(new Color(30, 30, 30, 232));
		panelComponent.setPreferredLocation(new Point(4, 16));
		panelComponent.setPreferredSize(new Dimension(292, 0));
		panelComponent.setGap(new Point(0, 2));
		panelComponent.setBorder(new Rectangle(6, 6, 6, 6));
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		slotOverlay.refreshState();
		panelComponent.getChildren().clear();
		GeSlotHighlightOverlay.SetupDisplay setup = slotOverlay.getSetupDisplay();
		if (setup != null)
		{
			SlotTrackerService.View view = slotOverlay.getCurrentView();
			panelComponent.getChildren().add(TitleComponent.builder()
				.text(setup.itemName + (setup.isBuy ? " · BUY" : " · SELL"))
				.color(theme.HIGHLIGHT)
				.build());
			List<GeSlotInfoFormatter.Row> rows = setup.isBuy
				? GeSlotInfoFormatter.buySetupRows(setup.price, setup.offerPrice, view.priceUpdatedAt,
					config.slotCheckSeconds(), System.currentTimeMillis(), view.failed, theme)
				: GeSlotInfoFormatter.sellSetupRows(setup.price, setup.offerPrice, setup.averageBuyPrice,
					view.priceUpdatedAt, config.slotCheckSeconds(), System.currentTimeMillis(), view.failed, theme);
			addRows(rows);
			return super.render(graphics);
		}
		if (!slotOverlay.isGeOpen())
		{
			return null;
		}
		SlotDisplay display = slotOverlay.getHoveredSlot();
		if (display == null || display.offer == null)
		{
			return null;
		}

		String name = SlotCard.resolveItemName(display.price, display.offer);
		String side = display.offer.isBuy ? "BUY" : "SELL";
		panelComponent.getChildren().add(TitleComponent.builder()
			.text(name + " · " + side)
			.color(theme.HIGHLIGHT)
			.build());

		SlotTrackerService.View view = slotOverlay.getCurrentView();
		Long averageBuyPrice = display.offer.isBuy ? null
			: slotOverlay.getAverageBuyPrice(display.offer.itemId);
		List<GeSlotInfoFormatter.Row> rows = GeSlotInfoFormatter.rows(display.offer, display.price,
			display.status, averageBuyPrice, view.priceUpdatedAt, config.slotCheckSeconds(),
			System.currentTimeMillis(), view.failed, theme);
		addRows(rows);
		return super.render(graphics);
	}

	private void addRows(List<GeSlotInfoFormatter.Row> rows)
	{
		for (GeSlotInfoFormatter.Row row : rows)
		{
			panelComponent.getChildren().add(LineComponent.builder()
				.left(row.label)
				.right(row.value)
				.leftColor(theme.SECONDARY)
				.rightColor(row.color)
				.leftFont(theme.smallFont)
				.rightFont(theme.smallFont)
				.build());
		}
	}
}
