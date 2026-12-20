package com.gppilot;

import com.gppilot.api.dto.TimeArbitrageResponse;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import javax.imageio.ImageIO;
import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;
import org.junit.Test;
import static org.junit.Assert.*;

public class GpPilotPluginTest
{
	@Test
	public void navigationIconIsSixteenPixelPng() throws IOException
	{
		try (InputStream input = GpPilotPlugin.class.getResourceAsStream("icon.png"))
		{
			assertNotNull("GpPilot navigation icon resource should be available", input);
			BufferedImage icon = ImageIO.read(input);
			assertNotNull("GpPilot navigation icon must be a valid PNG", icon);
			assertEquals(16, icon.getWidth());
			assertEquals(16, icon.getHeight());
		}
	}

	@Test
	public void indexesValidPlansByItemIdForTheGeInfobox()
	{
		TimeArbitrageResponse.Opportunity plan = new TimeArbitrageResponse.Opportunity();
		plan.id = 4151;
		plan.buyHour = 6;
		plan.sellHour = 14;
		TimeArbitrageResponse.Opportunity invalid = new TimeArbitrageResponse.Opportunity();
		invalid.id = -1;

		Map<Integer, TimeArbitrageResponse.Opportunity> plans =
			GpPilotPlugin.indexPlans(Arrays.asList(null, invalid, plan));

		assertSame(plan, plans.get(4151));
		assertEquals(1, plans.size());
		try
		{
			plans.clear();
			fail("Plan index should be immutable");
		}
		catch (UnsupportedOperationException expected)
		{
			assertSame(plan, plans.get(4151));
		}
		assertTrue(GpPilotPlugin.indexPlans(Collections.emptyList()).isEmpty());
	}

	@SuppressWarnings("unchecked")
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(GpPilotPlugin.class);
		RuneLite.main(args);
	}
}
