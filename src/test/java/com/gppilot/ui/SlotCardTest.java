package com.gppilot.ui;

import com.gppilot.api.dto.PriceItem;
import com.gppilot.slots.SlotSnapshot;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class SlotCardTest
{
	@Test
	public void displaysOneBasedExchangeSlotNumbersWithTheItemName()
	{
		assertEquals("Slot 1 · Orange", SlotCard.slotHeading(0, "Orange"));
		assertEquals("Slot 8 · Nickel ore", SlotCard.slotHeading(7, "Nickel ore"));
	}

	@Test
	public void resolvesItemNameWithoutLookingUpDefinitionsOnTheSwingThread()
	{
		SlotSnapshot offer = new SlotSnapshot(0, 42, "Orange", 100, 1, 0, 0,
			SlotSnapshot.OfferState.BUYING, 0);

		assertEquals("Orange", SlotCard.resolveItemName(null, offer));
		assertEquals("Item 42", SlotCard.resolveItemName(null,
			new SlotSnapshot(0, 42, 100, 1, 0, 0, SlotSnapshot.OfferState.BUYING, 0)));

		PriceItem price = new PriceItem();
		price.name = "Orange API name";
		assertEquals("Orange API name", SlotCard.resolveItemName(price, offer));
	}
}
