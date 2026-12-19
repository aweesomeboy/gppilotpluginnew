package com.gppilot.ui;

import com.gppilot.api.dto.PriceItem;
import com.gppilot.slots.SlotCostBasisLedger;
import com.gppilot.slots.SlotSnapshot;
import com.gppilot.slots.SlotStatus;
import com.gppilot.util.Format;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class GeSlotInfoFormatter
{
	private GeSlotInfoFormatter()
	{
	}

	static List<Row> rows(SlotSnapshot offer, PriceItem price, SlotStatus status,
		SlotCostBasisLedger.CostBasis costBasis, long priceUpdatedAt, int refreshSeconds,
		long nowMillis, boolean priceFailed, GpPilotTheme theme)
	{
		List<Row> rows = new ArrayList<>();
		rows.add(new Row("Status", status == null ? "Waiting for prices" : status.label,
			theme.slotStatusColor(status)));

		long buyPrice = offer.price;
		if (offer.isBuy && !offer.isActive() && costBasis != null)
		{
			buyPrice = costBasis.averagePrice;
		}
		Long netProfit = offer.isBuy
			? projectedBuyNet(price, buyPrice) : projectedSellNet(offer.price, costBasis);
		Long investment = offer.isBuy ? Long.valueOf(buyPrice)
			: costBasis == null ? null : costBasis.averagePrice;
		Double roi = netProfit == null || investment == null || investment <= 0
			? null : netProfit * 100.0 / investment;
		rows.add(new Row("Net", Format.exactGp(netProfit), profitColor(netProfit, theme)));
		rows.add(new Row("ROI", Format.percent(roi), profitColor(netProfit, theme)));

		rows.add(new Row("Buy", Format.exactGp(price == null ? null : price.instantSellPrice), theme.BODY));
		rows.add(new Row("Sell", Format.exactGp(price == null ? null : price.instantBuyPrice), theme.BODY));
		rows.add(new Row("BE sell", offer.isBuy
			? Format.exactGp(breakEvenSellPrice(buyPrice)) : "—", theme.BODY));
		rows.add(new Row("Cost basis", costBasisText(costBasis), theme.BODY));
		rows.add(new Row("Liquidity (5m / 24h)", price == null ? "— / —"
			: Format.exactNumber(price.volume5m) + " / " + Format.exactNumber(price.volume24h), theme.BODY));
		rows.add(new Row("Offer", Format.exactGp(offer.price), theme.BODY));
		rows.add(new Row("Progress", Format.exactNumber(offer.quantitySold) + " / "
			+ Format.exactNumber(offer.totalQuantity), theme.BODY));
		rows.add(new Row("Volume-only ETA", volumeOnlyEta(offer, price), theme.SECONDARY));
		rows.add(new Row("Next refresh", nextRefresh(priceUpdatedAt, refreshSeconds, nowMillis, priceFailed),
			theme.SECONDARY));
		return Collections.unmodifiableList(rows);
	}

	static List<Row> setupRows(String side, PriceItem price, long setupPrice,
		SlotCostBasisLedger.CostBasis costBasis, long priceUpdatedAt, int refreshSeconds,
		long nowMillis, boolean priceFailed, GpPilotTheme theme)
	{
		List<Row> rows = new ArrayList<>();
		boolean isBuy = "BUY".equals(side);
		long effectivePrice = setupPrice;
		if (!isBuy && effectivePrice <= 0 && price != null && price.instantBuyPrice != null)
		{
			effectivePrice = price.instantBuyPrice;
		}
		Long netProfit = isBuy
			? projectedBuyNet(price, setupPrice) : projectedSellNet(effectivePrice, costBasis);
		Long investment = isBuy
			? setupPrice > 0 ? Long.valueOf(setupPrice) : null
			: costBasis == null ? null : costBasis.averagePrice;
		Double roi = netProfit == null || investment == null || investment <= 0
			? null : netProfit * 100.0 / investment;
		rows.add(new Row("Status", (isBuy ? "Buy" : "Sell") + " setup",
			isBuy ? theme.PROFIT : theme.SELL_TEXT));

		rows.add(new Row("Net", Format.exactGp(netProfit), profitColor(netProfit, theme)));
		rows.add(new Row("ROI", Format.percent(roi), profitColor(netProfit, theme)));
		rows.add(new Row("Buy", Format.exactGp(price == null ? null : price.instantSellPrice), theme.BODY));
		rows.add(new Row("Sell", Format.exactGp(price == null ? null : price.instantBuyPrice), theme.BODY));
		rows.add(new Row(isBuy ? "Your bid" : "Your ask",
			Format.exactGp(setupPrice > 0 ? setupPrice : null), theme.BODY));
		if (!isBuy)
		{
			rows.add(new Row("Cost basis", costBasisText(costBasis), theme.BODY));
		}
		rows.add(new Row("Liquidity (5m / 24h)", price == null ? "— / —"
			: Format.exactNumber(price.volume5m) + " / " + Format.exactNumber(price.volume24h), theme.BODY));
		rows.add(new Row("Next refresh", nextRefresh(priceUpdatedAt, refreshSeconds, nowMillis, priceFailed),
			theme.SECONDARY));
		return Collections.unmodifiableList(rows);
	}

	static Long projectedBuyNet(PriceItem price, long buyPrice)
	{
		if (price == null || price.instantBuyPrice == null || buyPrice <= 0)
		{
			return null;
		}
		return price.instantBuyPrice - Format.geTax(price.instantBuyPrice) - buyPrice;
	}

	static Long projectedSellNet(long sellPrice, SlotCostBasisLedger.CostBasis costBasis)
	{
		if (sellPrice <= 0 || costBasis == null)
		{
			return null;
		}
		return sellPrice - Format.geTax(sellPrice) - costBasis.averagePrice;
	}

	static List<Row> recommendationRows(GeRecommendationService.Snapshot snapshot, GpPilotTheme theme)
	{
		if (snapshot == null || snapshot.status == GeRecommendationService.Status.IDLE)
		{
			return Collections.emptyList();
		}
		String label = "AI " + snapshot.side + " · info";
		if (snapshot.status == GeRecommendationService.Status.LOADING)
		{
			return Collections.singletonList(new Row(label, "Loading", theme.SECONDARY));
		}
		if (snapshot.status == GeRecommendationService.Status.NOT_FOUND)
		{
			return Collections.singletonList(new Row(label, "No market data", theme.SECONDARY));
		}
		if (snapshot.status == GeRecommendationService.Status.RATE_LIMITED)
		{
			return Collections.singletonList(new Row(label, "Rate limited", theme.WARNING));
		}
		if (snapshot.status != GeRecommendationService.Status.READY || snapshot.response == null)
		{
			return Collections.singletonList(new Row(label, "Unavailable", theme.SECONDARY));
		}

		String signal;
		Color color;
		switch (snapshot.response.signal)
		{
			case "favorable":
				signal = "Favorable";
				color = theme.PROFIT;
				break;
			case "caution":
				signal = "Caution";
				color = theme.WARNING;
				break;
			case "avoid":
				signal = "Avoid";
				color = theme.LOSS;
				break;
			case "hold":
				signal = "Hold";
				color = theme.SECONDARY;
				break;
			default:
				return Collections.singletonList(new Row(label, "Unavailable", theme.SECONDARY));
		}
		String detail = snapshot.response.recommendation.replaceAll("[\\p{Cntrl}]+", " ")
			.replaceAll("\\s+", " ").trim();
		List<Row> rows = new ArrayList<>(2);
		rows.add(new Row(label, signal, color));
		if (!detail.isEmpty())
		{
			rows.add(new Row(detail, "", theme.BODY, true));
		}
		return Collections.unmodifiableList(rows);
	}

	private static String costBasisText(SlotCostBasisLedger.CostBasis costBasis)
	{
		return costBasis == null ? "Not tracked"
			: Format.exactGp(costBasis.averagePrice) + " · " + Format.exactNumber(costBasis.quantity) + " owned";
	}

	static String volumeOnlyEta(SlotSnapshot offer, PriceItem price)
	{
		if (!offer.isActive())
		{
			return offer.state == SlotSnapshot.OfferState.BOUGHT || offer.state == SlotSnapshot.OfferState.SOLD
				? "Complete" : "—";
		}

		long remaining = Math.max(0L, (long) offer.totalQuantity - offer.quantitySold);
		if (remaining == 0)
		{
			return "Complete";
		}
		if (price == null || price.volume24h == null || price.volume24h <= 0)
		{
			return "Unavailable";
		}

		double estimateMinutes = remaining * 1_440.0 / price.volume24h;
		if (!Double.isFinite(estimateMinutes))
		{
			return "Unavailable";
		}
		if (estimateMinutes < 1)
		{
			return "<1m";
		}

		long minutes = (long) Math.ceil(estimateMinutes);
		if (minutes < 60)
		{
			return "≈ " + minutes + "m";
		}
		long hours = minutes / 60;
		long leftoverMinutes = minutes % 60;
		if (hours < 24)
		{
			return "≈ " + hours + "h" + (leftoverMinutes == 0 ? "" : " " + leftoverMinutes + "m");
		}
		long days = hours / 24;
		long leftoverHours = hours % 24;
		return "≈ " + days + "d" + (leftoverHours == 0 ? "" : " " + leftoverHours + "h");
	}

	static long breakEvenSellPrice(long buyPrice)
	{
		if (buyPrice <= 0)
		{
			return buyPrice;
		}
		long low = buyPrice;
		long high = buyPrice;
		while (high - Format.geTax(high) < buyPrice)
		{
			high *= 2;
		}
		while (low < high)
		{
			long middle = low + (high - low) / 2;
			if (middle - Format.geTax(middle) >= buyPrice)
			{
				high = middle;
			}
			else
			{
				low = middle + 1;
			}
		}
		return low;
	}

	private static String nextRefresh(long updatedAt, int refreshSeconds, long nowMillis, boolean priceFailed)
	{
		if (priceFailed)
		{
			return "Prices unavailable";
		}
		if (updatedAt <= 0)
		{
			return "Waiting for prices";
		}
		long elapsed = Math.max(0, (nowMillis - updatedAt) / 1000L);
		long remaining = Math.max(0, refreshSeconds - elapsed);
		return "≈ " + remaining + "s";
	}

	private static Color profitColor(Long value, GpPilotTheme theme)
	{
		if (value == null)
		{
			return theme.SECONDARY;
		}
		return value > 0 ? theme.PROFIT : value < 0 ? theme.LOSS : theme.SECONDARY;
	}

	static final class Row
	{
		final String label;
		final String value;
		final Color color;
		final boolean fullWidth;

		Row(String label, String value, Color color)
		{
			this(label, value, color, false);
		}

		Row(String label, String value, Color color, boolean fullWidth)
		{
			this.label = label;
			this.value = value;
			this.color = color;
			this.fullWidth = fullWidth;
		}
	}
}
