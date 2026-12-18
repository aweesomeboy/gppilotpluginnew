package com.gppilot.ui;

import com.gppilot.GpPilotConfig;
import com.gppilot.api.GpPilotClient;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class FilterBarSearchAliasesTest
{
	@Test
	public void normalizesAliasesAndPreservesOrdinarySearchTerms()
	{
		assertEquals("rune", FilterBar.normalizeSearchQuery(" RUNES "));
		assertEquals("law rune", FilterBar.normalizeSearchQuery("runes law"));
		assertEquals("grimy", FilterBar.normalizeSearchQuery("herb"));
		assertEquals("grimy", FilterBar.normalizeSearchQuery("herbs"));
		assertEquals("grimy ranarr", FilterBar.normalizeSearchQuery("herbs ranarr"));
		assertEquals("grimy ranarr", FilterBar.normalizeSearchQuery("ranarr herbs"));
		assertEquals("Grimy", FilterBar.normalizeSearchQuery("Grimy herbs"));
		assertEquals("Goat horn dust", FilterBar.normalizeSearchQuery("Goat horn dust"));
		assertEquals("Rune scimitar", FilterBar.normalizeSearchQuery("Rune scimitar"));
	}

	@Test
	public void categoryAliasDoesNotAlterSortParameter() throws Exception
	{
		ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
		FilterBar[] bar = new FilterBar[1];
		Map<?, ?>[] parameters = new Map<?, ?>[1];
		try
		{
			SwingUtilities.invokeAndWait(() -> {
				bar[0] = new FilterBar(GpPilotClient.Tab.FLIPS, new GpPilotConfig() { },
					new GpPilotTheme(), executor, ignored -> { });
				JTextField search = findSearchField(bar[0]);
				assertNotNull(search);
				FocusEvent focus = new FocusEvent(search, FocusEvent.FOCUS_GAINED);
				for (FocusListener listener : search.getFocusListeners())
				{
					listener.focusGained(focus);
				}
				search.setText("herb");
				assertTrue(bar[0].isHerbCategoryQuery());

				parameters[0] = bar[0].parameters();
			});

			assertEquals("grimy", parameters[0].get("q"));
			assertEquals("potential", parameters[0].get("sort"));
		}
		finally
		{
			if (bar[0] != null)
			{
				SwingUtilities.invokeAndWait(bar[0]::dispose);
			}
			executor.shutdownNow();
		}
	}

	private static JTextField findSearchField(Container parent)
	{
		for (Component child : parent.getComponents())
		{
			if (child instanceof JTextField
				&& ((JTextField) child).getToolTipText() != null
				&& ((JTextField) child).getToolTipText().startsWith("Search names or category aliases"))
			{
				return (JTextField) child;
			}
			if (child instanceof Container)
			{
				JTextField field = findSearchField((Container) child);
				if (field != null) return field;
			}
		}
		return null;
	}

}
