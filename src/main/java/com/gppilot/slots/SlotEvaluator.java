package com.gppilot.slots;

import com.gppilot.api.dto.PriceItem;
import com.gppilot.util.Format;
import java.util.Set;

public final class SlotEvaluator
{
	private SlotEvaluator()
	{
	}

	public static SlotStatus evaluate(SlotSnapshot offer, PriceItem market, Set<Integer> missingIds,
		Long referencePrice, double tolerancePercent, int staleMinutes, double moveThresholdPercent,
		long moveMinimumGp, long nowMillis)
	{
		if (offer.state == SlotSnapshot.OfferState.CANCELLED_BUY
			|| offer.state == SlotSnapshot.OfferState.CANCELLED_SELL)
		{
			return status(SlotStatus.Kind.CANCELLED, "Cancelled");
		}
		if (offer.state == SlotSnapshot.OfferState.BOUGHT || offer.state == SlotSnapshot.OfferState.SOLD)
		{
			long average = offer.quantitySold <= 0 ? 0 : offer.spent / offer.quantitySold;
			return status(SlotStatus.Kind.COMPLETE, (offer.isBuy ? "Bought " : "Sold ")
				+ Format.exactNumber(offer.quantitySold) + " · avg " + Format.exactNumber(average));
		}
		if (missingIds != null && missingIds.contains(offer.itemId))
		{
			return status(SlotStatus.Kind.UNKNOWN, "No price data");
		}
		if (market == null)
		{
			return status(SlotStatus.Kind.LOW_ACTIVITY, "Low activity · waiting for price");
		}

		Long buy = market.instantBuyPrice;
		Long sell = market.instantSellPrice;
		if (!fresh(buy, market.instantBuyTime, staleMinutes, nowMillis)
			|| !fresh(sell, market.instantSellTime, staleMinutes, nowMillis))
		{
			return status(SlotStatus.Kind.LOW_ACTIVITY, "Low activity · last trade "
				+ Format.relativeTimeSeconds(market.instantBuyTime));
		}

		long buyTolerance = tolerance(buy, tolerancePercent);
		long sellTolerance = tolerance(sell, tolerancePercent);
		SlotStatus.Kind kind;
		String label;
		if (offer.isBuy && offer.price < sell - sellTolerance)
		{
			kind = SlotStatus.Kind.OUTBID;
			label = "Outbid · market " + Format.exactNumber(sell) + " ("
				+ Format.signedProfit(sell - offer.price) + ")";
		}
		else if (offer.isBuy && offer.price > buy + buyTolerance)
		{
			kind = SlotStatus.Kind.OVERPAYING;
			label = "Overpaying · market " + Format.exactNumber(buy) + " ("
				+ Format.signedProfit(buy - offer.price) + ")";
		}
		else if (!offer.isBuy && offer.price > buy + buyTolerance)
		{
			kind = SlotStatus.Kind.UNDERCUT;
			label = "Undercut · market " + Format.exactNumber(buy) + " ("
				+ Format.signedProfit(buy - offer.price) + ")";
		}
		else if (!offer.isBuy && offer.price < sell - sellTolerance)
		{
			kind = SlotStatus.Kind.UNDERPRICED;
			label = "Underpriced · market " + Format.exactNumber(sell) + " ("
				+ Format.signedProfit(sell - offer.price) + ")";
		}
		else
		{
			kind = SlotStatus.Kind.COMPETITIVE;
			label = "Competitive";
		}

		Long currentReference = offer.isBuy ? sell : buy;
		Double movePercent = null;
		String moveWarning = null;
		if (referencePrice != null && referencePrice > 0 && currentReference != null)
		{
			long difference = currentReference - referencePrice;
			movePercent = difference * 100.0 / referencePrice;
			if (Math.abs(movePercent) >= moveThresholdPercent && Math.abs(difference) >= moveMinimumGp)
			{
				boolean up = difference > 0;
				String sign = up ? "+" : "−";
				String reason = offer.isBuy
					? (up ? "may not fill" : "you may be overpaying")
					: (up ? "you may be underpricing" : "may not sell");
				moveWarning = (up ? "▲" : "▼") + " Market " + sign
					+ Format.percent(Math.abs(movePercent)) + " since placed · " + reason;
			}
		}
		Long reference = offer.isBuy ? sell : buy;
		return new SlotStatus(kind, Math.max(buyTolerance, sellTolerance), reference, referencePrice,
			movePercent, moveWarning, label);
	}

	private static boolean fresh(Long price, Long tradeTimeSeconds, int staleMinutes, long nowMillis)
	{
		if (price == null || price <= 0 || tradeTimeSeconds == null || tradeTimeSeconds <= 0)
		{
			return false;
		}
		long tradeTimeMillis = tradeTimeSeconds > 10_000_000_000L
			? tradeTimeSeconds : tradeTimeSeconds * 1000L;
		return nowMillis - tradeTimeMillis <= staleMinutes * 60_000L;
	}

	private static long tolerance(Long price, double percent)
	{
		return price == null ? 1 : Math.max(1L, (long) Math.ceil(price * percent / 100.0));
	}

	private static SlotStatus status(SlotStatus.Kind kind, String label)
	{
		return new SlotStatus(kind, 0, null, null, null, null, label);
	}
}
