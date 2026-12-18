package com.gppilot.ui;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class GeSearchSuggestionTest
{
	@Test
	public void validatesItemIdAndCanonicalName()
	{
		assertEquals("Goat horn dust",
			GeSearchSuggestion.validateItemName(10304, " goat horn dust ", "Goat horn dust", 20000));
	}

	@Test
	public void rejectsInvalidItemIdsAndNames()
	{
		assertNull(GeSearchSuggestion.validateItemName(0, "Coins", "Coins", 20000));
		assertNull(GeSearchSuggestion.validateItemName(-1, "Coins", "Coins", 20000));
		assertNull(GeSearchSuggestion.validateItemName(20000, "Coins", "Coins", 20000));
		assertNull(GeSearchSuggestion.validateItemName(1, null, "Coins", 20000));
		assertNull(GeSearchSuggestion.validateItemName(1, "  ", "Coins", 20000));
		assertNull(GeSearchSuggestion.validateItemName(1, "Unknown item", "Coins", 20000));
		assertNull(GeSearchSuggestion.validateItemName(1, "Goat horn dust", "Coins", 20000));
	}
}
