package com.gppilot.slots;

public final class SlotSnapshot
{
	public enum OfferState
	{
		EMPTY, BUYING, SELLING, BOUGHT, SOLD, CANCELLED_BUY, CANCELLED_SELL
	}

	public final int slot;
	public final int itemId;
	public final String itemName;
	public final long price;
	public final int totalQuantity;
	public final int quantitySold;
	public final long spent;
	public final OfferState state;
	public final boolean isBuy;
	public final long lastChangedMillis;

	public SlotSnapshot(int slot, int itemId, long price, int totalQuantity, int quantitySold, long spent,
		OfferState state, long lastChangedMillis)
	{
		this(slot, itemId, null, price, totalQuantity, quantitySold, spent, state, lastChangedMillis);
	}

	public SlotSnapshot(int slot, int itemId, String itemName, long price, int totalQuantity,
		int quantitySold, long spent, OfferState state, long lastChangedMillis)
	{
		this.slot = slot;
		this.itemId = itemId;
		this.itemName = itemName;
		this.price = price;
		this.totalQuantity = totalQuantity;
		this.quantitySold = quantitySold;
		this.spent = spent;
		this.state = state;
		this.isBuy = state == OfferState.BUYING || state == OfferState.BOUGHT
			|| state == OfferState.CANCELLED_BUY;
		this.lastChangedMillis = lastChangedMillis;
	}

	public boolean isActive()
	{
		return state == OfferState.BUYING || state == OfferState.SELLING;
	}

	public boolean isEmpty()
	{
		return state == OfferState.EMPTY;
	}

	public boolean sameOffer(SlotSnapshot other)
	{
		return other != null && itemId == other.itemId && price == other.price && isBuy == other.isBuy;
	}
}
