package com.gppilot.alerts;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class AlertServiceTest
{
	@Test
	public void manualAssistUsesTenSecondPollingAndRateLimit()
	{
		assertEquals(10L, AlertService.pollIntervalSeconds(true, 2));
		assertEquals(10_000L, AlertService.minimumCheckGapMillis(true));
	}

	@Test
	public void normalAlertPollingKeepsConfiguredMinimums()
	{
		assertEquals(120L, AlertService.pollIntervalSeconds(false, 2));
		assertEquals(60L, AlertService.pollIntervalSeconds(false, 0));
		assertEquals(60_000L, AlertService.minimumCheckGapMillis(false));
	}
}
