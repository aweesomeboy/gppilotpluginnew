package com.gppilot.ui;

import com.gppilot.api.dto.PriceItem;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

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
}
