package com.gppilot.ui;

import com.gppilot.api.dto.PriceItem;
import com.gppilot.api.dto.TimeArbitrageResponse;
import com.gppilot.slots.SlotCostBasisLedger;
import com.gppilot.slots.SlotSnapshot;
import com.gppilot.slots.SlotStatus;
import java.awt.Color;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class GeSlotInfoFormatterTest
{
	@Test
	public void formatsMarketAndOfferDetailsUsingAvailableVolumeIntervals()
	{
		GpPilotTheme theme = new GpPilotTheme();
		SlotSnapshot offer = new SlotSnapshot(0, 100, "Orange", 100, 10, 3, 300,
			SlotSnapshot.OfferState.BUYING, 0);
		PriceItem price = new PriceItem();
		price.netProfit = 15L;
		price.instantSellPrice = 100L;
		price.instantBuyPrice = 125L;
		price.volume5m = 11L;
		price.volume24h = 55L;
		SlotStatus status = new SlotStatus(SlotStatus.Kind.COMPETITIVE, 1, 100L, 100L,
			null, null, "Competitive");

		List<GeSlotInfoFormatter.Row> rows = GeSlotInfoFormatter.rows(offer, price, status, null,
			980_000L, 60, 1_000_000L, false, theme);

		assertEquals("Competitive", value(rows, "Status"));
		assertEquals("23 gp", value(rows, "Net"));
		assertEquals("23.0%", value(rows, "ROI"));
		assertEquals("100 gp", value(rows, "Buy"));
		assertEquals("125 gp", value(rows, "Sell"));
		assertEquals("102 gp", value(rows, "BE sell"));
		assertEquals("Not tracked", value(rows, "Cost basis"));
		assertEquals("11 / 55", value(rows, "Liquidity (5m / 24h)"));
		assertEquals("≈ 40s", value(rows, "Next refresh"));
	}

	@Test
	public void formatsSellSetupMarketDetailsBeforeAnOfferExists()
	{
		GpPilotTheme theme = new GpPilotTheme();
		PriceItem price = new PriceItem();
		price.netProfit = 15L;
		price.instantSellPrice = 100L;
		price.instantBuyPrice = 125L;
		price.geTax = 2L;
		price.volume5m = 11L;
		price.volume24h = 55L;
		SlotCostBasisLedger.CostBasis basis = costBasis(1, 100);

		List<GeSlotInfoFormatter.Row> rows = GeSlotInfoFormatter.setupRows("SELL", price, 130,
			basis, 980_000L, 60, 1_000_000L, false, theme);

		assertEquals("Sell setup", value(rows, "Status"));
		assertEquals("28 gp", value(rows, "Net"));
		assertEquals("28.0%", value(rows, "ROI"));
		assertEquals("100 gp", value(rows, "Buy"));
		assertEquals("125 gp", value(rows, "Sell"));
		assertEquals("130 gp", value(rows, "Your ask"));
		assertEquals("100 gp · 1 owned", value(rows, "Cost basis"));
		assertEquals("11 / 55", value(rows, "Liquidity (5m / 24h)"));
		assertEquals("≈ 40s", value(rows, "Next refresh"));
	}

	@Test
	public void estimatesBuySetupProfitFromEnteredPriceAndMarketSellPrice()
	{
		GpPilotTheme theme = new GpPilotTheme();
		PriceItem price = new PriceItem();
		price.netProfit = 15L;
		price.instantSellPrice = 100L;
		price.instantBuyPrice = 125L;

		List<GeSlotInfoFormatter.Row> rows = GeSlotInfoFormatter.setupRows("BUY", price, 110L,
			null, 980_000L, 60, 1_000_000L, false, theme);

		assertEquals("Buy setup", value(rows, "Status"));
		assertEquals("110 gp", value(rows, "Your bid"));
		assertEquals("13 gp", value(rows, "Net"));
	}

	@Test
	public void showsTrackedCostBasisProfitForAnActiveSellOffer()
	{
		GpPilotTheme theme = new GpPilotTheme();
		SlotSnapshot offer = new SlotSnapshot(0, 100, "Orange", 125, 10, 2, 230,
			SlotSnapshot.OfferState.SELLING, 0);
		PriceItem price = new PriceItem();
		price.instantSellPrice = 100L;
		SlotStatus status = new SlotStatus(SlotStatus.Kind.COMPETITIVE, 0, 125L, 100L,
			null, null, "Competitive");
		SlotCostBasisLedger.CostBasis basis = costBasis(10, 1_000);

		List<GeSlotInfoFormatter.Row> rows = GeSlotInfoFormatter.rows(offer, price, status, basis,
			980_000L, 60, 1_000_000L, false, theme);

		assertEquals("100 gp · 10 owned", value(rows, "Cost basis"));
		assertEquals("23 gp", value(rows, "Net"));
	}

	@Test
	public void formatsBuySetupMarketDetailsBeforeAnOfferExists()
	{
		GpPilotTheme theme = new GpPilotTheme();
		PriceItem price = new PriceItem();
		price.netProfit = 15L;
		price.instantSellPrice = 100L;
		price.instantBuyPrice = 125L;
		price.geTax = 2L;
		price.volume5m = 11L;
		price.volume24h = 55L;

		List<GeSlotInfoFormatter.Row> rows = GeSlotInfoFormatter.setupRows("BUY", price, 100,
			null, 980_000L, 60, 1_000_000L, false, theme);

		assertEquals("Buy setup", value(rows, "Status"));
		assertEquals(theme.PROFIT, color(rows, "Status"));
		assertEquals("23 gp", value(rows, "Net"));
		assertEquals("23.0%", value(rows, "ROI"));
		assertEquals("100 gp", value(rows, "Buy"));
		assertEquals("125 gp", value(rows, "Sell"));
		assertEquals("100 gp", value(rows, "Your bid"));
		assertEquals("11 / 55", value(rows, "Liquidity (5m / 24h)"));
		assertEquals("≈ 40s", value(rows, "Next refresh"));
	}

	@Test
	public void recognizesBuyAndSellOfferSetupTypes()
	{
		assertEquals("BUY", GeSlotHighlightOverlay.setupSide(0));
		assertEquals("SELL", GeSlotHighlightOverlay.setupSide(1));
		assertEquals(null, GeSlotHighlightOverlay.setupSide(2));
	}

	@Test
	public void showsMatchingPlanBuyAndSellHoursInSetupInfobox()
	{
		GpPilotTheme theme = new GpPilotTheme();
		TimeArbitrageResponse.Opportunity plan = new TimeArbitrageResponse.Opportunity();
		plan.id = 4151;
		plan.buyHour = 6;
		plan.sellHour = 14;
		PriceItem price = new PriceItem();
		price.instantSellPrice = 100L;
		price.instantBuyPrice = 125L;

		List<GeSlotInfoFormatter.Row> rows = GeSlotInfoFormatter.setupRows("SELL", price, 130,
			null, 980_000L, 60, 1_000_000L, false, plan, 4151, theme);

		assertEquals("06:00 UTC", value(rows, "Est. buy time"));
		assertEquals("14:00 UTC", value(rows, "Est. sell time"));

		List<GeSlotInfoFormatter.Row> otherItemRows = GeSlotInfoFormatter.setupRows("SELL", price, 130,
			null, 980_000L, 60, 1_000_000L, false, plan, 4152, theme);
		assertNull(otherItemRows.stream().filter(row -> "Est. buy time".equals(row.label)).findFirst().orElse(null));
	}

	@Test
	public void leavesMarketMetricsUnavailableWhenPricesAreMissing()
	{
		GpPilotTheme theme = new GpPilotTheme();
		SlotSnapshot offer = new SlotSnapshot(0, 100, "Orange", 100, 10, 3, 300,
			SlotSnapshot.OfferState.BUYING, 0);
		SlotStatus status = new SlotStatus(SlotStatus.Kind.UNKNOWN, 0, null, null,
			null, null, "No price data");

		List<GeSlotInfoFormatter.Row> rows = GeSlotInfoFormatter.rows(offer, null, status, null,
			0, 60, 1_000_000L, false, theme);

		assertEquals("No price data", value(rows, "Status"));
		assertEquals("—", value(rows, "Net"));
		assertEquals("—", value(rows, "ROI"));
		assertEquals("— / —", value(rows, "Liquidity (5m / 24h)"));
		assertEquals("Waiting for prices", value(rows, "Next refresh"));
	}

	@Test
	public void leavesSellProfitUnavailableWithoutTrackedCostBasis()
	{
		GpPilotTheme theme = new GpPilotTheme();
		SlotSnapshot offer = new SlotSnapshot(0, 100, "Orange", 125, 10, 0, 0,
			SlotSnapshot.OfferState.SELLING, 0);

		List<GeSlotInfoFormatter.Row> rows = GeSlotInfoFormatter.rows(offer, null,
			status(SlotStatus.Kind.UNKNOWN), null,
			0, 60, 1_000_000L, false, theme);

		assertEquals("—", value(rows, "Net"));
		assertEquals("—", value(rows, "ROI"));
		assertEquals("Not tracked", value(rows, "Cost basis"));
	}

	private static SlotCostBasisLedger.CostBasis costBasis(long quantity, long totalCost)
	{
		SlotCostBasisLedger ledger = new SlotCostBasisLedger();
		ledger.observe(new SlotSnapshot(0, 100, 100, (int) quantity, (int) quantity, totalCost,
			SlotSnapshot.OfferState.BUYING, 0), false);
		return ledger.get(100);
	}

	@Test
	public void usesExistingSlotStatusColorsForTheGameOverlay()
	{
		GpPilotTheme theme = new GpPilotTheme();
		assertEquals(theme.PROFIT, theme.slotStatusColor(status(SlotStatus.Kind.COMPETITIVE)));
		assertEquals(theme.LOSS, theme.slotStatusColor(status(SlotStatus.Kind.OUTBID)));
		assertEquals(theme.WARNING, theme.slotStatusColor(status(SlotStatus.Kind.OVERPAYING)));
		assertEquals(theme.INFO, theme.slotStatusColor(status(SlotStatus.Kind.COMPLETE)));
		assertEquals(theme.SECONDARY, theme.slotStatusColor(status(SlotStatus.Kind.UNKNOWN)));
		assertEquals(theme.PROFIT, theme.slotOverlayColor(status(SlotStatus.Kind.UNKNOWN), true));
		assertEquals(theme.SELL_TEXT, theme.slotOverlayColor(status(SlotStatus.Kind.UNKNOWN), false));
	}

	@Test
	public void clipsSlotHighlightsToTheVisibleGrandExchangeWindow()
	{
		assertEquals(new java.awt.Rectangle(10, 20, 40, 30),
			GeSlotHighlightOverlay.clipToGeWindow(
				new java.awt.Rectangle(10, 20, 80, 90), new java.awt.Rectangle(0, 0, 50, 50)));
		assertEquals(new java.awt.Rectangle(0, 0, 0, 0),
			GeSlotHighlightOverlay.clipToGeWindow(
				new java.awt.Rectangle(60, 60, 20, 20), new java.awt.Rectangle(0, 0, 50, 50)));
	}

	@Test
	public void positionsSlotRowsInsideTheGrandExchangeFrame()
	{
		java.awt.Rectangle frame = new java.awt.Rectangle(100, 200, 480, 300);
		java.awt.Rectangle widget = new java.awt.Rectangle(112, 800, 110, 120);

		assertEquals(new java.awt.Rectangle(112, 268, 110, 107),
			GeSlotHighlightOverlay.slotBoundsInFrame(widget, frame, 0));
		assertEquals(new java.awt.Rectangle(112, 380, 110, 117),
			GeSlotHighlightOverlay.slotBoundsInFrame(widget, frame, 4));
		assertEquals(new java.awt.Rectangle(0, 0, 0, 0),
			GeSlotHighlightOverlay.slotBoundsInFrame(widget, frame, 8));
	}

	@Test
	public void retainsHoveredOfferWhenPointerLeavesAndClearsOnEmptySlot()
	{
		assertEquals(3, GeSlotHighlightOverlay.updatePinnedSlotIndex(-1, 3, true));
		assertEquals(3, GeSlotHighlightOverlay.updatePinnedSlotIndex(3, -1, false));
		assertEquals(-1, GeSlotHighlightOverlay.updatePinnedSlotIndex(3, 5, false));
	}

	private static String value(List<GeSlotInfoFormatter.Row> rows, String label)
	{
		for (GeSlotInfoFormatter.Row row : rows)
		{
			if (label.equals(row.label))
			{
				return row.value;
			}
		}
		throw new AssertionError("Missing row: " + label);
	}

	private static Color color(List<GeSlotInfoFormatter.Row> rows, String label)
	{
		for (GeSlotInfoFormatter.Row row : rows)
		{
			if (label.equals(row.label))
			{
				return row.color;
			}
		}
		throw new AssertionError("Missing row: " + label);
	}

	private static SlotStatus status(SlotStatus.Kind kind)
	{
		return new SlotStatus(kind, 0, null, null, null, null, kind.name());
	}
}
