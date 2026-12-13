package com.gppilot.slots;

import org.junit.Test;
import static org.junit.Assert.*;

public class SlotTrackerServiceTest
{
	@Test
	public void ignoresTransientEmptyOffersThroughFirstTickAfterLogin()
	{
		assertTrue(SlotTrackerService.isTransientEmptyDuringLogin(100, 100));
		assertTrue(SlotTrackerService.isTransientEmptyDuringLogin(101, 100));
		assertFalse(SlotTrackerService.isTransientEmptyDuringLogin(102, 100));
	}
}
