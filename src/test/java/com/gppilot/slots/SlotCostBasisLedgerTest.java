package com.gppilot.slots;

import org.junit.Test;
import static org.junit.Assert.*;

public class SlotCostBasisLedgerTest
{
	@Test
	public void averagesIncrementalBuyFillsAndDoesNotCountDuplicateUpdates()
	{
		SlotCostBasisLedger ledger = new SlotCostBasisLedger();

		assertTrue(ledger.observe(offer(0, 100, true, 10, 2, 200,
			SlotSnapshot.OfferState.BUYING), false));
		assertTrue(ledger.observe(offer(0, 100, true, 10, 4, 420,
			SlotSnapshot.OfferState.BUYING), false));
		assertFalse(ledger.observe(offer(0, 100, true, 10, 4, 420,
			SlotSnapshot.OfferState.BUYING), false));

		SlotCostBasisLedger.CostBasis basis = ledger.get(100);
		assertEquals(4, basis.quantity);
		assertEquals(420, basis.totalCost);
		assertEquals(105, basis.averagePrice);
	}

	@Test
	public void saleFillsConsumeTrackedCostBasisOnce()
	{
		SlotCostBasisLedger ledger = new SlotCostBasisLedger();
		ledger.observe(offer(0, 100, true, 10, 10, 1_000,
			SlotSnapshot.OfferState.BUYING), false);

		SlotSnapshot sale = offer(1, 100, false, 8, 3, 375, SlotSnapshot.OfferState.SELLING);
		assertTrue(ledger.observe(sale, false));
		assertFalse(ledger.observe(sale, false));

		SlotCostBasisLedger.CostBasis basis = ledger.get(100);
		assertEquals(7, basis.quantity);
		assertEquals(700, basis.totalCost);
		assertEquals(100, basis.averagePrice);
	}

	@Test
	public void recognizesNewOfferInReusedSlot()
	{
		SlotCostBasisLedger ledger = new SlotCostBasisLedger();
		ledger.observe(offer(0, 100, true, 2, 2, 200,
			SlotSnapshot.OfferState.BOUGHT), false);
		ledger.observe(offer(0, 100, true, 2, 0, 0,
			SlotSnapshot.OfferState.BUYING), false);
		ledger.observe(offer(0, 100, true, 2, 1, 110,
			SlotSnapshot.OfferState.BUYING), false);

		SlotCostBasisLedger.CostBasis basis = ledger.get(100);
		assertEquals(3, basis.quantity);
		assertEquals(310, basis.totalCost);
		assertEquals(103, basis.averagePrice);
	}

	@Test
	public void skipsUnknownCompletedBuyAlreadyPresentAtLogin()
	{
		SlotCostBasisLedger ledger = new SlotCostBasisLedger();

		ledger.observe(offer(0, 100, true, 5, 5, 500,
			SlotSnapshot.OfferState.BOUGHT), true);

		assertNull(ledger.get(100));
	}

	@Test
	public void restoresBasisAndOfferProgressFromPersistedState()
	{
		SlotCostBasisLedger original = new SlotCostBasisLedger();
		original.observe(offer(0, 100, true, 10, 2, 200,
			SlotSnapshot.OfferState.BUYING), false);
		SlotCostBasisLedger restored = new SlotCostBasisLedger(original.snapshot());

		assertFalse(restored.observe(offer(0, 100, true, 10, 2, 200,
			SlotSnapshot.OfferState.BUYING), true));
		assertEquals(2, restored.get(100).quantity);
	}

	private static SlotSnapshot offer(int slot, int itemId, boolean buy, int totalQuantity,
		int quantitySold, long spent, SlotSnapshot.OfferState state)
	{
		long price = 100;
		if (!buy)
		{
			price = 125;
		}
		return new SlotSnapshot(slot, itemId, price, totalQuantity, quantitySold, spent, state, 0);
	}
}
