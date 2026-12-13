package com.gppilot.ui;

import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.FlipItem;
import com.gppilot.api.dto.FluxItem;
import java.awt.Dimension;
import java.awt.Insets;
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

	@Test
	public void expandedFluxCardAllocatesEnoughHeightForAllDetails()
	{
		FluxItem item = new FluxItem();
		item.name = "Opal";
		item.instantBuyPrice = 100L;
		item.instantSellPrice = 120L;
		item.averageBuyPrice5m = 110L;
		item.averageSellPrice5m = 115L;
		item.averageBuyPrice24h = 105L;
		item.averageSellPrice24h = 118L;
		item.priceChangePercent = 1.2;
		item.volumeSpike = 1.5;
		item.volume5m = 500L;

		ResultCard card = new ResultCard(item, GpPilotClient.Tab.FLUX, new GpPilotTheme(),
			null, 0, false, null, ignored -> { });
		card.setExpanded(true);

		Dimension detailsSize = card.getComponent(1).getPreferredSize();
		Insets insets = card.getInsets();
		assertTrue("Expanded details must fit inside the card",
			card.getPreferredSize().height >= detailsSize.height + insets.top + insets.bottom);
	}
}
