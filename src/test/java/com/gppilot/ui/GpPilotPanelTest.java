package com.gppilot.ui;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class GpPilotPanelTest
{
	@Test
	public void backsOffExponentiallyAndHonorsServerRetryAfter()
	{
		long now = 1_000L;

		assertEquals(6_000L, GpPilotPanel.planRetryAt(now, 1, 0));
		assertEquals(11_000L, GpPilotPanel.planRetryAt(now, 2, 0));
		assertEquals(30_000L, GpPilotPanel.planRetryAt(now, 1, 30_000L));
		assertEquals(301_000L, GpPilotPanel.planRetryAt(now, 99, 0));
	}
}
