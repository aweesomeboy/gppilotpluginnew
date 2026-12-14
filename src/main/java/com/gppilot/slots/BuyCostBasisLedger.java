package com.gppilot.slots;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BuyCostBasisLedger
{
	private static final Logger log = LoggerFactory.getLogger(BuyCostBasisLedger.class);

	private Map<Integer, Position> positions = new HashMap<>();
	private Map<Integer, OfferProgress> offerProgress = new HashMap<>();

	public static BuyCostBasisLedger fromJson(String json, Gson gson)
	{
		if (json == null || json.trim().isEmpty())
		{
			return new BuyCostBasisLedger();
		}

		try
		{
			BuyCostBasisLedger ledger = gson.fromJson(json, BuyCostBasisLedger.class);
			if (ledger == null)
			{
				return new BuyCostBasisLedger();
			}
			if (ledger.positions == null)
			{
				ledger.positions = new HashMap<>();
			}
			if (ledger.offerProgress == null)
			{
				ledger.offerProgress = new HashMap<>();
			}
			return ledger;
		}
		catch (JsonParseException e)
		{
			log.warn("Invalid saved GE buy cost basis; starting a new local ledger", e);
			return new BuyCostBasisLedger();
		}
	}

	public synchronized boolean observe(SlotSnapshot offer)
	{
		if (offer == null || offer.isEmpty())
		{
			return false;
		}

		OfferProgress previous = offerProgress.get(offer.slot);
		boolean sameOffer = previous != null && previous.matches(offer);
		boolean reopened = sameOffer && isTerminal(previous.state) && offer.isActive();
		boolean reset = !sameOffer || reopened || offer.quantitySold < previous.filledQuantity
			|| offer.spent < previous.spent;

		int previousFilled = reset ? 0 : previous.filledQuantity;
		long previousSpent = reset ? 0 : previous.spent;
		int filledDelta = Math.max(0, offer.quantitySold - previousFilled);
		long spentDelta = Math.max(0, offer.spent - previousSpent);

		boolean positionChanged = false;
		if (filledDelta > 0 && offer.isBuy && spentDelta > 0)
		{
			Position position = positions.computeIfAbsent(offer.itemId, ignored -> new Position());
			position.heldQuantity += filledDelta;
			position.totalCost += spentDelta;
			positionChanged = true;
		}
		else if (filledDelta > 0 && !offer.isBuy)
		{
			positionChanged = applySale(offer.itemId, filledDelta);
		}

		OfferProgress next = new OfferProgress(offer);
		boolean progressChanged = previous == null || !next.sameAs(previous);
		offerProgress.put(offer.slot, next);
		return positionChanged || progressChanged;
	}

	public synchronized boolean clearSlot(int slot)
	{
		return offerProgress.remove(slot) != null;
	}

	public synchronized Long averageBuyPrice(int itemId)
	{
		Position position = positions.get(itemId);
		if (position == null || position.heldQuantity <= 0 || position.totalCost <= 0)
		{
			return null;
		}
		return Math.round(position.totalCost / (double) position.heldQuantity);
	}

	public synchronized long heldQuantity(int itemId)
	{
		Position position = positions.get(itemId);
		return position == null ? 0 : position.heldQuantity;
	}

	public synchronized String toJson(Gson gson)
	{
		return gson.toJson(this);
	}

	private boolean applySale(int itemId, int soldQuantity)
	{
		Position position = positions.get(itemId);
		if (position == null || position.heldQuantity <= 0)
		{
			return false;
		}

		long sold = Math.min(soldQuantity, position.heldQuantity);
		if (sold == position.heldQuantity)
		{
			positions.remove(itemId);
			return true;
		}

		long removedCost = Math.round(position.totalCost * (sold / (double) position.heldQuantity));
		position.heldQuantity -= sold;
		position.totalCost = Math.max(0, position.totalCost - removedCost);
		return true;
	}

	private static boolean isTerminal(SlotSnapshot.OfferState state)
	{
		return state == SlotSnapshot.OfferState.BOUGHT
			|| state == SlotSnapshot.OfferState.SOLD
			|| state == SlotSnapshot.OfferState.CANCELLED_BUY
			|| state == SlotSnapshot.OfferState.CANCELLED_SELL;
	}

	private static final class Position
	{
		private long heldQuantity;
		private long totalCost;
	}

	private static final class OfferProgress
	{
		private int itemId;
		private boolean isBuy;
		private long price;
		private int totalQuantity;
		private int filledQuantity;
		private long spent;
		private SlotSnapshot.OfferState state;

		private OfferProgress()
		{
		}

		private OfferProgress(SlotSnapshot offer)
		{
			itemId = offer.itemId;
			isBuy = offer.isBuy;
			price = offer.price;
			totalQuantity = offer.totalQuantity;
			filledQuantity = offer.quantitySold;
			spent = offer.spent;
			state = offer.state;
		}

		private boolean matches(SlotSnapshot offer)
		{
			return itemId == offer.itemId && isBuy == offer.isBuy && price == offer.price
				&& totalQuantity == offer.totalQuantity;
		}

		private boolean sameAs(OfferProgress other)
		{
			return itemId == other.itemId && isBuy == other.isBuy && price == other.price
				&& totalQuantity == other.totalQuantity && filledQuantity == other.filledQuantity
				&& spent == other.spent && state == other.state;
		}
	}
}
