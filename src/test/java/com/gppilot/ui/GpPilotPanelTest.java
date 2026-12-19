package com.gppilot.ui;

import com.gppilot.api.dto.FluxItem;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class GpPilotPanelTest
{
	@Test
	public void averagesNonNullFluxPercentages()
	{
		FluxItem rising = new FluxItem();
		rising.priceChangePercent = 12.0;
		FluxItem falling = new FluxItem();
		falling.priceChangePercent = 4.0;
		FluxItem withoutChange = new FluxItem();

		assertEquals(Double.valueOf(8.0),
			GpPilotPanel.averageRoi(Arrays.asList(rising, falling, withoutChange)));
	}

	@Test
	public void returnsNoAverageWhenItemsHaveNoPercentages()
	{
		assertNull(GpPilotPanel.averageRoi(Collections.singletonList(new FluxItem())));
	}
}
