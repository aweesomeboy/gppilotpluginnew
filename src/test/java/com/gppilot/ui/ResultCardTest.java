package com.gppilot.ui;

import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.FlipItem;
import org.junit.Test;
import static org.junit.Assert.*;

public class ResultCardTest
{
	@Test
	public void initializesTheItemBeforeRendering()
	{
		FlipItem item = new FlipItem();
		item.name = "Example";
		ResultCard card = new ResultCard(item, GpPilotClient.Tab.FLIPS, new GpPilotTheme(),
			null, 0, false, null, ignored -> { });
		assertEquals(-1, card.itemId());
	}
}
