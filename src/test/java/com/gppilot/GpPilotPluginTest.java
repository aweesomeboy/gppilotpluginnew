package com.gppilot;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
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

	@SuppressWarnings("unchecked")
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(GpPilotPlugin.class);
		RuneLite.main(args);
	}
}
