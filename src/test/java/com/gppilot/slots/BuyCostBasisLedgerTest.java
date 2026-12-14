package com.gppilot.slots;

import com.google.gson.Gson;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class BuyCostBasisLedgerTest
{
	private final Gson gson = new Gson();

	@Test
	public void averagesActualSpendAcrossIncrementalBuyFills()
	{
		BuyCostBasisLedger ledger = new BuyCostBasisLedger();

		ledger.observe(offer(0, 100, true, 10, 2, 200, SlotSnapshot.OfferState.BUYING));
		ledger.observe(offer(0, 100, true, 10, 5, 515, SlotSnapshot.OfferState.BUYING));

		assertEquals(Long.valueOf(103), ledger.averageBuyPrice(100));
		assertEquals(5, ledger.heldQuantity(100));
	}

	@Test
	public void sellingReducesHeldUnitsAndClearsBasisWhenPositionIsClosed()
	{
		BuyCostBasisLedger ledger = new BuyCostBasisLedger();
		ledger.observe(offer(0, 100, true, 5, 5, 515, SlotSnapshot.OfferState.BOUGHT));

		ledger.observe(offer(1, 100, false, 5, 2, 230, SlotSnapshot.OfferState.SELLING));
		assertEquals(3, ledger.heldQuantity(100));
		assertEquals(Long.valueOf(103), ledger.averageBuyPrice(100));

		ledger.observe(offer(1, 100, false, 5, 5, 575, SlotSnapshot.OfferState.SOLD));
		assertNull(ledger.averageBuyPrice(100));
		assertEquals(0, ledger.heldQuantity(100));
	}

	@Test
	public void restoredOfferProgressDoesNotCountTheSameFillsTwice()
	{
		BuyCostBasisLedger ledger = new BuyCostBasisLedger();
		ledger.observe(offer(0, 100, true, 5, 2, 206, SlotSnapshot.OfferState.BUYING));

		BuyCostBasisLedger restored = BuyCostBasisLedger.fromJson(ledger.toJson(gson), gson);
		assertEquals(false, restored.observe(
			offer(0, 100, true, 5, 2, 206, SlotSnapshot.OfferState.BUYING)));
		restored.observe(offer(0, 100, true, 5, 4, 420, SlotSnapshot.OfferState.BUYING));

		assertEquals(Long.valueOf(105), restored.averageBuyPrice(100));
		assertEquals(4, restored.heldQuantity(100));
	}

	@Test
	public void reusedTerminalSlotStartsANewOfferBaseline()
	{
		BuyCostBasisLedger ledger = new BuyCostBasisLedger();
		ledger.observe(offer(0, 100, true, 2, 2, 200, SlotSnapshot.OfferState.BOUGHT));
		ledger.observe(offer(0, 100, true, 2, 0, 0, SlotSnapshot.OfferState.BUYING));
		ledger.observe(offer(0, 100, true, 2, 1, 115, SlotSnapshot.OfferState.BUYING));

		assertEquals(3, ledger.heldQuantity(100));
		assertEquals(Long.valueOf(105), ledger.averageBuyPrice(100));
	}

	@Test
	public void ignoresSellsWhenNoTrackedBasisExists()
	{
		BuyCostBasisLedger ledger = new BuyCostBasisLedger();

		ledger.observe(offer(0, 200, false, 4, 4, 500, SlotSnapshot.OfferState.SOLD));

		assertNull(ledger.averageBuyPrice(200));
		assertEquals(0, ledger.heldQuantity(200));
	}

	private static SlotSnapshot offer(int slot, int itemId, boolean buy, int total, int filled,
		long spent, SlotSnapshot.OfferState state)
	{
		return new SlotSnapshot(slot, itemId, buy ? 100 : 150, total, filled, spent, state, 0);
	}
}
