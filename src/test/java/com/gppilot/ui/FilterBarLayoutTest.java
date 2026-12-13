package com.gppilot.ui;

import com.gppilot.GpPilotConfig;
import com.gppilot.api.GpPilotClient;
import java.awt.Component;
import java.awt.Container;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import javax.swing.JButton;
import org.junit.Test;
import static org.junit.Assert.*;

public class FilterBarLayoutTest
{
	@Test
	public void collapsedFiltersDoNotReserveTheAdvancedDrawerHeight()
	{
		ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
		try
		{
			FilterBar bar = new FilterBar(GpPilotClient.Tab.FLUX, new GpPilotConfig() { },
				new GpPilotTheme(), executor, ignored -> { });
			int collapsedHeight = bar.getPreferredSize().height;
			JButton filters = findButton(bar, "Filters");
			assertNotNull(filters);
			filters.doClick();
			int expandedHeight = bar.getPreferredSize().height;

			assertTrue("Collapsed filters should keep the toolbar compact: " + collapsedHeight,
				collapsedHeight < 200);
			assertTrue("Expanding filters should increase the toolbar height: "
				+ collapsedHeight + " -> " + expandedHeight, expandedHeight > collapsedHeight);
		}
		finally
		{
			executor.shutdownNow();
		}
	}

	private static JButton findButton(Container parent, String text)
	{
		for (Component child : parent.getComponents())
		{
			if (child instanceof JButton && text.equals(((JButton) child).getText()))
			{
				return (JButton) child;
			}
			if (child instanceof Container)
			{
				JButton button = findButton((Container) child, text);
				if (button != null) return button;
			}
		}
		return null;
	}
}
