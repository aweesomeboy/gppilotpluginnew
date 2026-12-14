package com.gppilot.slots;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;

public final class SlotCostBasisLedger
{
	private final State state;

	public SlotCostBasisLedger()
	{
		this(new State());
	}

	public SlotCostBasisLedger(State state)
	{
		this.state = state == null ? new State() : state;
		if (this.state.positions == null)
		{
			this.state.positions = new HashMap<>();
		}
		if (this.state.offers == null)
		{
			this.state.offers = new HashMap<>();
		}
	}

	public synchronized CostBasis get(int itemId)
	{
		Position position = state.positions.get(itemId);
		return position == null || position.quantity <= 0
			? null : new CostBasis(position.quantity, position.totalCost);
	}

	public synchronized boolean observe(SlotSnapshot offer, boolean loginSnapshot)
	{
		if (offer == null || offer.isEmpty())
		{
			return false;
		}

		OfferProgress previous = state.offers.get(offer.slot);
		boolean sameOffer = previous != null && previous.matches(offer);
		boolean restarted = sameOffer && isTerminal(previous.state) && offer.isActive();
		boolean progressReset = sameOffer
			&& (offer.quantitySold < previous.quantitySold || offer.spent < previous.spent);
		boolean newOffer = !sameOffer || restarted || progressReset;
		long previousQuantity = newOffer ? 0 : previous.quantitySold;
		long previousSpent = newOffer ? 0 : previous.spent;
		long quantityDelta = offer.quantitySold - previousQuantity;
		long spentDelta = offer.spent - previousSpent;
		boolean firstCompletedBuyAtLogin = loginSnapshot && previous == null
			&& offer.isBuy && !offer.isActive();

		if (!firstCompletedBuyAtLogin && quantityDelta > 0)
		{
			if (offer.isBuy && spentDelta > 0)
			{
				addPurchase(offer.itemId, quantityDelta, spentDelta);
			}
			else if (!offer.isBuy)
			{
				consumePurchase(offer.itemId, quantityDelta);
			}
		}

		OfferProgress current = new OfferProgress(offer);
		if (current.equals(previous))
		{
			return false;
		}
		state.offers.put(offer.slot, current);
		return true;
	}

	public synchronized boolean clearOffer(int slot)
	{
		return state.offers.remove(slot) != null;
	}

	public synchronized State snapshot()
	{
		State copy = new State();
		for (Map.Entry<Integer, Position> entry : state.positions.entrySet())
		{
			copy.positions.put(entry.getKey(), new Position(entry.getValue()));
		}
		for (Map.Entry<Integer, OfferProgress> entry : state.offers.entrySet())
		{
			copy.offers.put(entry.getKey(), new OfferProgress(entry.getValue()));
		}
		return copy;
	}

	public synchronized boolean isEmpty()
	{
		return state.positions.isEmpty() && state.offers.isEmpty();
	}

	private void addPurchase(int itemId, long quantity, long totalCost)
	{
		Position position = state.positions.computeIfAbsent(itemId, ignored -> new Position());
		try
		{
			long nextQuantity = Math.addExact(position.quantity, quantity);
			long nextCost = Math.addExact(position.totalCost, totalCost);
			position.quantity = nextQuantity;
			position.totalCost = nextCost;
		}
		catch (ArithmeticException e)
		{
			org.slf4j.LoggerFactory.getLogger(SlotCostBasisLedger.class)
				.warn("Could not update cost basis for item {}; value exceeded supported range", itemId, e);
		}
	}

	private void consumePurchase(int itemId, long quantity)
	{
		Position position = state.positions.get(itemId);
		if (position == null || position.quantity <= 0)
		{
			return;
		}

		long consumedQuantity = Math.min(quantity, position.quantity);
		long consumedCost = consumedQuantity == position.quantity
			? position.totalCost
			: BigInteger.valueOf(position.totalCost)
				.multiply(BigInteger.valueOf(consumedQuantity))
				.divide(BigInteger.valueOf(position.quantity))
				.longValue();
		position.quantity -= consumedQuantity;
		position.totalCost -= consumedCost;
		if (position.quantity == 0)
		{
			state.positions.remove(itemId);
		}
	}

	private static boolean isTerminal(SlotSnapshot.OfferState state)
	{
		return state == SlotSnapshot.OfferState.BOUGHT || state == SlotSnapshot.OfferState.SOLD
			|| state == SlotSnapshot.OfferState.CANCELLED_BUY
			|| state == SlotSnapshot.OfferState.CANCELLED_SELL;
	}

	public static final class CostBasis
	{
		public final long quantity;
		public final long totalCost;
		public final long averagePrice;

		private CostBasis(long quantity, long totalCost)
		{
			this.quantity = quantity;
			this.totalCost = totalCost;
			this.averagePrice = Math.round(totalCost / (double) quantity);
		}
	}

	public static final class State
	{
		private Map<Integer, Position> positions = new HashMap<>();
		private Map<Integer, OfferProgress> offers = new HashMap<>();
	}

	private static final class Position
	{
		private long quantity;
		private long totalCost;

		private Position()
		{
		}

		private Position(Position other)
		{
			quantity = other.quantity;
			totalCost = other.totalCost;
		}
	}

	private static final class OfferProgress
	{
		private int itemId;
		private boolean isBuy;
		private long price;
		private int totalQuantity;
		private int quantitySold;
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
			quantitySold = offer.quantitySold;
			spent = offer.spent;
			state = offer.state;
		}

		private OfferProgress(OfferProgress other)
		{
			itemId = other.itemId;
			isBuy = other.isBuy;
			price = other.price;
			totalQuantity = other.totalQuantity;
			quantitySold = other.quantitySold;
			spent = other.spent;
			state = other.state;
		}

		private boolean matches(SlotSnapshot offer)
		{
			return itemId == offer.itemId && isBuy == offer.isBuy && price == offer.price
				&& totalQuantity == offer.totalQuantity;
		}

		@Override
		public boolean equals(Object other)
		{
			if (!(other instanceof OfferProgress))
			{
				return false;
			}
			OfferProgress that = (OfferProgress) other;
			return itemId == that.itemId && isBuy == that.isBuy && price == that.price
				&& totalQuantity == that.totalQuantity && quantitySold == that.quantitySold
				&& spent == that.spent && state == that.state;
		}

		@Override
		public int hashCode()
		{
			return java.util.Objects.hash(itemId, isBuy, price, totalQuantity, quantitySold, spent, state);
		}
	}
}
