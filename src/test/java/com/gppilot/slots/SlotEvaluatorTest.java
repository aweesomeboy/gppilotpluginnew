package com.gppilot.slots;

import com.gppilot.api.dto.PriceItem;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class SlotEvaluatorTest
{
	private static final long NOW = 1_767_225_600_000L;

	@Test
	public void evaluatesBuyAndSellStatesAgainstTheirRelevantMarkets()
	{
		assertKind(offer(true, 990, SlotSnapshot.OfferState.BUYING), market(1000L, 1000L),
			SlotStatus.Kind.OUTBID);
		assertKind(offer(true, 1010, SlotSnapshot.OfferState.BUYING), market(1000L, 1000L),
			SlotStatus.Kind.OVERPAYING);
		assertKind(offer(false, 1010, SlotSnapshot.OfferState.SELLING), market(1000L, 1000L),
			SlotStatus.Kind.UNDERCUT);
		assertKind(offer(false, 990, SlotSnapshot.OfferState.SELLING), market(1000L, 1000L),
			SlotStatus.Kind.UNDERPRICED);
		assertKind(offer(true, 1000, SlotSnapshot.OfferState.BUYING), market(1000L, 1000L),
			SlotStatus.Kind.COMPETITIVE);
	}

	@Test
	public void toleranceEdgesAreCompetitiveAndTerminalStatesTakePrecedence()
	{
		assertKind(offer(true, 995, SlotSnapshot.OfferState.BUYING), market(1000L, 1000L),
			SlotStatus.Kind.COMPETITIVE);
		assertKind(offer(true, 1005, SlotSnapshot.OfferState.BUYING), market(1000L, 1000L),
			SlotStatus.Kind.COMPETITIVE);
		assertKind(offer(true, 1, SlotSnapshot.OfferState.BOUGHT), null, SlotStatus.Kind.COMPLETE);
		assertKind(offer(false, 1, SlotSnapshot.OfferState.SOLD), null, SlotStatus.Kind.COMPLETE);
		assertKind(offer(true, 1, SlotSnapshot.OfferState.CANCELLED_BUY), null,
			SlotStatus.Kind.CANCELLED);
		assertKind(offer(false, 1, SlotSnapshot.OfferState.CANCELLED_SELL), null,
			SlotStatus.Kind.CANCELLED);
	}

	@Test
	public void missingNullAndStalePricesAreExplicit()
	{
		assertKind(offer(true, 1000, SlotSnapshot.OfferState.BUYING), null, SlotStatus.Kind.LOW_ACTIVITY);
		assertKind(offer(true, 1000, SlotSnapshot.OfferState.BUYING), market(null, 1000L),
			SlotStatus.Kind.LOW_ACTIVITY);
		assertKind(offer(true, 1000, SlotSnapshot.OfferState.BUYING), market(1000L, 1000L,
			NOW / 1000 - 3600), SlotStatus.Kind.LOW_ACTIVITY);
		SlotStatus missing = SlotEvaluator.evaluate(offer(true, 1000, SlotSnapshot.OfferState.BUYING),
			null, Collections.singleton(42), null, 0.5, 30, 3.0, 5, NOW);
		assertEquals(SlotStatus.Kind.UNKNOWN, missing.kind);
	}

	@Test
	public void movedWarningHonorsPercentAndAbsoluteThresholdsForBothSides()
	{
		SlotStatus buyUp = evaluateMove(true, 1040, 1000);
		assertNotNull(buyUp.moveWarning);
		assertTrue(buyUp.moveWarning.contains("▲ Market +4.0%"));
		assertTrue(buyUp.moveWarning.contains("may not fill"));
		assertNull(evaluateMove(true, 1029, 1000).moveWarning);
		assertNull(evaluateMove(true, 1004, 1000).moveWarning);

		SlotStatus sellDown = evaluateMove(false, 960, 1000);
		assertNotNull(sellDown.moveWarning);
		assertTrue(sellDown.moveWarning.contains("▼ Market −4.0%"));
		assertTrue(sellDown.moveWarning.contains("may not sell"));
		SlotStatus buyDown = evaluateMove(true, 960, 1000);
		assertNotNull(buyDown.moveWarning);
		assertTrue(buyDown.moveWarning.contains("you may be overpaying"));
		SlotStatus sellUp = evaluateMove(false, 1040, 1000);
		assertNotNull(sellUp.moveWarning);
		assertTrue(sellUp.moveWarning.contains("you may be underpricing"));
	}

	private static SlotStatus evaluateMove(boolean buy, long instantSell, long reference)
	{
		PriceItem price = buy
			? market(1000L, instantSell, NOW / 1000 - 60)
			: market(instantSell, 1000L, NOW / 1000 - 60);
		return SlotEvaluator.evaluate(offer(buy, 1000, buy ? SlotSnapshot.OfferState.BUYING
			: SlotSnapshot.OfferState.SELLING), price, null, reference, 0.5, 30, 3.0, 5, NOW);
	}

	private static void assertKind(SlotSnapshot offer, PriceItem price, SlotStatus.Kind expected)
	{
		SlotStatus status = SlotEvaluator.evaluate(offer, price, null, null, 0.5, 30, 3.0, 5, NOW);
		assertEquals(expected, status.kind);
	}

	private static SlotSnapshot offer(boolean buy, long price, SlotSnapshot.OfferState state)
	{
		return new SlotSnapshot(0, 42, price, 100, 25, 50_000, state, NOW);
	}

	private static PriceItem market(Long buy, Long sell)
	{
		return market(buy, sell, NOW / 1000 - 60);
	}

	private static PriceItem market(Long buy, Long sell, long time)
	{
		PriceItem item = new PriceItem();
		item.instantBuyPrice = buy;
		item.instantSellPrice = sell;
		item.instantBuyTime = time;
		item.instantSellTime = time;
		return item;
	}
}
