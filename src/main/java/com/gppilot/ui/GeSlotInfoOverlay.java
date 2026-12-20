package com.gppilot.ui;

import com.gppilot.GpPilotConfig;
import com.gppilot.GpPilotPlugin;
import com.gppilot.api.dto.TimeArbitrageResponse;
import com.gppilot.slots.SlotTrackerService;
import com.gppilot.slots.SlotTrackerService.SlotDisplay;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.List;
import java.util.function.IntFunction;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

public final class GeSlotInfoOverlay extends OverlayPanel
{
	private static final int INFO_PANEL_WIDTH = 360;
	private final GeSlotHighlightOverlay slotOverlay;
	private final GeRecommendationService recommendationService;
	private final Client client;
	private final GpPilotConfig config;
	private final GpPilotTheme theme;
	private final IntFunction<TimeArbitrageResponse.Opportunity> planForItem;

	public GeSlotInfoOverlay(GpPilotPlugin plugin, Client client, GeSlotHighlightOverlay slotOverlay,
		GeRecommendationService recommendationService, GpPilotConfig config, GpPilotTheme theme,
		IntFunction<TimeArbitrageResponse.Opportunity> planForItem)
	{
		super(plugin);
		this.client = client;
		this.slotOverlay = slotOverlay;
		this.recommendationService = recommendationService;
		this.config = config;
		this.theme = theme;
		this.planForItem = planForItem;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setPriority(PRIORITY_HIGH);
		setResizable(false);
		panelComponent.setBackgroundColor(new Color(30, 30, 30, 232));
		panelComponent.setPreferredLocation(new Point(0, 0));
		panelComponent.setPreferredSize(new Dimension(INFO_PANEL_WIDTH, 0));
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
			GeRecommendationService.Snapshot recommendation = recommendationService.select(
				config.slotTrackerEnabled() && config.slotAiRecommendationsEnabled(), setup.itemId, setup.side);
			panelComponent.getChildren().add(TitleComponent.builder()
				.text(setup.itemName + " · " + setup.side)
				.color(theme.HIGHLIGHT)
				.build());
			addRows(GeSlotInfoFormatter.setupRows(setup.side, setup.price, setup.setupPrice,
				setup.costBasis, view.priceUpdatedAt, config.slotCheckSeconds(),
				System.currentTimeMillis(), view.failed, planForItem.apply(setup.itemId), setup.itemId, theme));
			int extraRecommendationLines = addRecommendationRows(recommendation, graphics);
			return renderOutsideGe(graphics, extraRecommendationLines);
		}
		if (!slotOverlay.isGeOpen())
		{
			recommendationService.clear();
			return null;
		}
		SlotDisplay display = slotOverlay.getHoveredSlot();
		if (display == null || display.offer == null)
		{
			recommendationService.clear();
			return null;
		}

		String name = SlotCard.resolveItemName(display.price, display.offer);
		String side = display.offer.isBuy ? "BUY" : "SELL";
		GeRecommendationService.Snapshot recommendation = recommendationService.select(
			config.slotTrackerEnabled() && config.slotAiRecommendationsEnabled(), display.offer.itemId, side);
		panelComponent.getChildren().add(TitleComponent.builder()
			.text(name + " · " + side)
			.color(theme.HIGHLIGHT)
			.build());

		SlotTrackerService.View view = slotOverlay.getCurrentView();
		List<GeSlotInfoFormatter.Row> rows = GeSlotInfoFormatter.rows(display.offer, display.price,
			display.status, display.costBasis, view.priceUpdatedAt, config.slotCheckSeconds(),
			System.currentTimeMillis(), view.failed, theme);
		addRows(rows);
		int extraRecommendationLines = addRecommendationRows(recommendation, graphics);
		return renderOutsideGe(graphics, extraRecommendationLines);
	}

	private int addRecommendationRows(GeRecommendationService.Snapshot snapshot, Graphics2D graphics)
	{
		FontMetrics metrics = graphics.getFontMetrics(theme.smallFont);
		int extraLines = 0;
		int safeTextWidth = GeSlotInfoPlacement.MIN_PANEL_WIDTH - 24;
		for (GeSlotInfoFormatter.Row row : GeSlotInfoFormatter.recommendationRows(snapshot, theme))
		{
			if (row.fullWidth)
			{
				extraLines += Math.max(0, wrappedLineCount(row.label, metrics, safeTextWidth) - 1);
				panelComponent.getChildren().add(LineComponent.builder()
					.left(row.label)
					.right("")
					.leftColor(row.color)
					.leftFont(theme.smallFont)
					.build());
			}
			else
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
		return extraLines;
	}

	private Dimension renderOutsideGe(Graphics2D graphics, int extraRecommendationLines)
	{
		Rectangle frameBounds = slotOverlay.getGeFrameBounds();
		if (frameBounds == null)
		{
			return null;
		}

		FontMetrics rowMetrics = graphics.getFontMetrics(theme.smallFont);
		FontMetrics titleMetrics = graphics.getFontMetrics(theme.titleFont);
		int childCount = panelComponent.getChildren().size();
		int estimatedHeight = 12 + titleMetrics.getHeight() + 6
			+ Math.max(0, childCount - 1) * (rowMetrics.getHeight() + 6)
			+ extraRecommendationLines * rowMetrics.getHeight();
		estimatedHeight = Math.max(estimatedHeight, getBounds().height);

		GeSlotInfoPlacement.Placement placement = GeSlotInfoPlacement.find(frameBounds,
			new Dimension(INFO_PANEL_WIDTH, estimatedHeight), client.getCanvasWidth(), client.getCanvasHeight());
		if (placement == null)
		{
			return null;
		}

		panelComponent.setPreferredSize(new Dimension(placement.size.width, 0));
		if (!placement.location.equals(getPreferredLocation()))
		{
			setPreferredLocation(placement.location);
			return null;
		}
		return super.render(graphics);
	}

	private static int wrappedLineCount(String text, FontMetrics metrics, int maxWidth)
	{
		int lines = 1;
		int lineWidth = 0;
		int spaceWidth = metrics.stringWidth(" ");
		for (String word : text.split(" "))
		{
			int wordWidth = metrics.stringWidth(word);
			if (lineWidth > 0 && lineWidth + spaceWidth + wordWidth > maxWidth)
			{
				lines++;
				lineWidth = wordWidth;
			}
			else
			{
				lineWidth += (lineWidth == 0 ? 0 : spaceWidth) + wordWidth;
			}
		}
		return lines;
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
