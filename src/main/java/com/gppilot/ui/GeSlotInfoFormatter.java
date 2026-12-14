package com.gppilot.ui;

import com.gppilot.api.dto.PriceItem;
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
		long priceUpdatedAt, int refreshSeconds, long nowMillis, boolean priceFailed, GpPilotTheme theme)
	{
		List<Row> rows = new ArrayList<>();
		rows.add(new Row("Status", status == null ? "Waiting for prices" : status.label,
			theme.slotStatusColor(status)));

		Long netProfit = price == null ? null : price.netProfit;
		rows.add(new Row("Net", Format.exactGp(netProfit), profitColor(netProfit, theme)));
		Long cost = price == null ? null : price.instantSellPrice;
		Double roi = netProfit == null || cost == null || cost <= 0
			? null : netProfit * 100.0 / cost;
		rows.add(new Row("ROI", Format.percent(roi), profitColor(netProfit, theme)));

		rows.add(new Row("Buy", Format.exactGp(price == null ? null : price.instantSellPrice), theme.BODY));
		rows.add(new Row("Sell", Format.exactGp(price == null ? null : price.instantBuyPrice), theme.BODY));
		rows.add(new Row("BE sell", offer.isBuy
			? Format.exactGp(breakEvenSellPrice(offer.price)) : "—", theme.BODY));
		rows.add(new Row("Liquidity (5m / 24h)", price == null ? "— / —"
			: Format.exactNumber(price.volume5m) + " / " + Format.exactNumber(price.volume24h), theme.BODY));
		Long afterTaxNet = netAfterTax(offer, price);
		rows.add(new Row("After tax", Format.exactGp(afterTaxNet), profitColor(afterTaxNet, theme)));
		rows.add(new Row("Offer", Format.exactGp(offer.price), theme.BODY));
		rows.add(new Row("Progress", Format.exactNumber(offer.quantitySold) + " / "
			+ Format.exactNumber(offer.totalQuantity), theme.BODY));
		rows.add(new Row("Next refresh", nextRefresh(priceUpdatedAt, refreshSeconds, nowMillis, priceFailed),
			theme.SECONDARY));
		return Collections.unmodifiableList(rows);
	}

	static List<Row> setupRows(String side, PriceItem price, long priceUpdatedAt, int refreshSeconds,
		long nowMillis, boolean priceFailed, GpPilotTheme theme)
	{
		List<Row> rows = new ArrayList<>();
		boolean isBuy = "BUY".equals(side);
		rows.add(new Row("Status", (isBuy ? "Buy" : "Sell") + " setup",
			isBuy ? theme.PROFIT : theme.SELL_TEXT));

		Long netProfit = price == null ? null : price.netProfit;
		Long cost = price == null ? null : price.instantSellPrice;
		Double roi = netProfit == null || cost == null || cost <= 0
			? null : netProfit * 100.0 / cost;
		rows.add(new Row("Net", Format.exactGp(netProfit), profitColor(netProfit, theme)));
		rows.add(new Row("ROI", Format.percent(roi), profitColor(netProfit, theme)));

		rows.add(new Row("Buy", Format.exactGp(price == null ? null : price.instantSellPrice), theme.BODY));
		rows.add(new Row("Sell", Format.exactGp(price == null ? null : price.instantBuyPrice), theme.BODY));
		rows.add(new Row("Liquidity (5m / 24h)", price == null ? "— / —"
			: Format.exactNumber(price.volume5m) + " / " + Format.exactNumber(price.volume24h), theme.BODY));
		Long afterTax = price == null || price.instantBuyPrice == null || price.geTax == null
			? null : price.instantBuyPrice - price.geTax;
		rows.add(new Row("After tax", Format.exactGp(afterTax), profitColor(afterTax, theme)));
		rows.add(new Row("Next refresh", nextRefresh(priceUpdatedAt, refreshSeconds, nowMillis, priceFailed),
			theme.SECONDARY));
		return Collections.unmodifiableList(rows);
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

	private static Long netAfterTax(SlotSnapshot offer, PriceItem price)
	{
		if (price == null)
		{
			return null;
		}
		if (offer.isBuy)
		{
			if (price.instantBuyPrice == null)
			{
				return null;
			}
			return price.instantBuyPrice - Format.geTax(price.instantBuyPrice) - offer.price;
		}
		if (price.instantSellPrice == null)
		{
			return null;
		}
		return offer.price - Format.geTax(offer.price) - price.instantSellPrice;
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

		Row(String label, String value, Color color)
		{
			this.label = label;
			this.value = value;
			this.color = color;
		}
	}
}
