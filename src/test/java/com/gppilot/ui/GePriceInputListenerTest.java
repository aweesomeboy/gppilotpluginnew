package com.gppilot.ui;

import com.gppilot.api.dto.PriceItem;
import com.gppilot.api.dto.TimeArbitrageResponse;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GePriceInputListenerTest
{
	@Test
	public void usesBuyQuoteForBuySetupAndSellQuoteForSellSetup()
	{
		PriceItem quote = new PriceItem();
		quote.instantSellPrice = 750L;
		quote.instantBuyPrice = 938L;

		assertEquals(750L, GePriceInputListener.priceForSetup(quote, false));
		assertEquals(938L, GePriceInputListener.priceForSetup(quote, true));
	}

	@Test
	public void missingOrInvalidQuoteDoesNotFillAnInput()
	{
		PriceItem quote = new PriceItem();
		quote.instantSellPrice = 0L;

		assertEquals(0L, GePriceInputListener.priceForSetup(null, false));
		assertEquals(0L, GePriceInputListener.priceForSetup(quote, false));
		assertEquals(0L, GePriceInputListener.priceForSetup(quote, true));
	}

	@Test
	public void usesActivePlanBuyAndSellPrices()
	{
		TimeArbitrageResponse.Opportunity plan = new TimeArbitrageResponse.Opportunity();
		plan.expectedBuyGp = 1_200_000.0;
		plan.expectedSellGp = 1_240_000.0;

		assertEquals(1_200_000L, GePriceInputListener.pilotPriceForSetup(plan, false));
		assertEquals(1_240_000L, GePriceInputListener.pilotPriceForSetup(plan, true));
	}

	@Test
	public void missingOrInvalidPlanPriceDoesNotFillAnInput()
	{
		TimeArbitrageResponse.Opportunity plan = new TimeArbitrageResponse.Opportunity();
		plan.expectedBuyGp = 0.0;

		assertEquals(0L, GePriceInputListener.pilotPriceForSetup(null, false));
		assertEquals(0L, GePriceInputListener.pilotPriceForSetup(plan, false));
		assertEquals(0L, GePriceInputListener.pilotPriceForSetup(plan, true));
	}

	@Test
	public void truncatesFractionalPilotPricesToWholeGp()
	{
		TimeArbitrageResponse.Opportunity plan = new TimeArbitrageResponse.Opportunity();
		plan.expectedBuyGp = 1.07;
		plan.expectedSellGp = 2.23;

		assertEquals(1L, GePriceInputListener.pilotPriceForSetup(plan, false));
		assertEquals(2L, GePriceInputListener.pilotPriceForSetup(plan, true));
	}

	@Test
	public void doesNotUseFractionalPricesThatTruncateToZero()
	{
		TimeArbitrageResponse.Opportunity plan = new TimeArbitrageResponse.Opportunity();
		plan.expectedBuyGp = 0.07;

		assertEquals(0L, GePriceInputListener.pilotPriceForSetup(plan, false));
	}

	@Test
	public void pilotOnlyHotkeyDoesNotConsumeBuyQuantityPrompt()
	{
		assertTrue(GePriceInputListener.handlesHotkeyInput(false, true,
			GePriceInputListener.InputType.PRICE));
		assertFalse(GePriceInputListener.handlesHotkeyInput(false, true,
			GePriceInputListener.InputType.QUANTITY));
		assertTrue(GePriceInputListener.handlesHotkeyInput(true, true,
			GePriceInputListener.InputType.QUANTITY));
		assertFalse(GePriceInputListener.handlesHotkeyInput(false, false,
			GePriceInputListener.InputType.PRICE));
	}

	@Test
	public void buyLimitFillsOnlyForBuyQuantityPrompts()
	{
		PriceItem quote = new PriceItem();
		quote.buyLimit4h = 13_000L;

		assertEquals(13_000L, GePriceInputListener.quantityForSetup(quote, false));
		assertEquals(0L, GePriceInputListener.quantityForSetup(quote, true));
	}

	@Test
	public void missingOrInvalidBuyLimitDoesNotFillQuantity()
	{
		PriceItem quote = new PriceItem();
		quote.buyLimit4h = 0L;

		assertEquals(0L, GePriceInputListener.quantityForSetup(null, false));
		assertEquals(0L, GePriceInputListener.quantityForSetup(quote, false));
	}

	@Test
	public void recognizesTheGameQuantityPromptText()
	{
		assertTrue(GePriceInputListener.InputType.QUANTITY
			.matchesPromptText("How many do you wish to buy?"));
		assertTrue(GePriceInputListener.InputType.QUANTITY.matchesPromptText("Enter quantity:"));
		assertFalse(GePriceInputListener.InputType.QUANTITY.matchesPromptText("Set a price for each item"));
	}
}
