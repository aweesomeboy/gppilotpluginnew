package com.gppilot.ui;

import com.gppilot.api.dto.TimeArbitrageResponse;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlanListTabTest
{
	@Test
	public void showsFreshnessPlanEvidenceAndAnObviousPilotStopControl() throws Exception
	{
		assertEquals("Price data: 20 Dec 2026 14:14 UTC",
			PlanListTab.priceUpdatedAt("2026-12-20T14:14:59.000Z"));
		assertEquals("Price update time unavailable", PlanListTab.priceUpdatedAt("not-a-date"));
		assertEquals("≈ 1.07 gp · Pilot: 1 gp", PlanListTab.pilotEstimate(1.07));
		assertEquals("+0.16 gp", PlanListTab.signedGp(0.16));

		AtomicReference<TimeArbitrageResponse.Opportunity> active = new AtomicReference<>();
		AtomicReference<List<TimeArbitrageResponse.Opportunity>> publishedPlans = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			PlanListTab tab = new PlanListTab(new GpPilotTheme(), null, active::set, publishedPlans::set);
			TimeArbitrageResponse response = new TimeArbitrageResponse();
			response.priceUpdatedAt = "2026-12-20T14:14:59.000Z";
			TimeArbitrageResponse.Opportunity plan = new TimeArbitrageResponse.Opportunity();
			plan.id = 7936;
			plan.name = "Pure essence";
			plan.expectedBuyGp = 1.07;
			plan.expectedSellGp = 2.23;
			plan.expectedNetGp = 0.16;
			plan.expectedNetPct = 14.95;
			plan.trades = 27;
			plan.wins = 27;
			plan.winPct = 100.0;
			plan.confidenceScore = 88;
			plan.qualityScore = 86;
			plan.trainingCycles = 53;
			plan.holdHours = 6;
			plan.worstNetPct = -8.5;
			plan.averageLossPct = -3.1;
			plan.lostOver5Count = 2;
			plan.lostOver5Pct = 5.0;
			plan.last14 = java.util.Arrays.asList("win", "loss", "none");
			response.items = Collections.singletonList(plan);
			tab.setResponse(response, false, null, () -> { });

			assertEquals(1, publishedPlans.get().size());
			assertTrue(allText(tab).contains("Price data: 20 Dec 2026 14:14 UTC"));
			assertTrue(allText(tab).contains("≈ 1.07 gp · Pilot: 1 gp"));

			JLabel name = findLabel(tab, "Pure essence");
			assertNotNull(name);
			MouseEvent click = new MouseEvent(name, MouseEvent.MOUSE_CLICKED,
				System.currentTimeMillis(), 0, 1, 1, 1, false);
			for (MouseListener listener : name.getMouseListeners())
			{
				listener.mouseClicked(click);
			}
			assertTrue(allText(tab).contains("88/100"));
			assertTrue(allText(tab).contains("53"));
			assertTrue(allText(tab).contains("Recent 14 (old→new)"));
			assertTrue(allText(tab).contains("WL·"));
			JButton pilot = findButton(tab, "Pilot");
			assertNotNull(pilot);
			pilot.doClick();
			assertTrue(tab.isPilotActive());
			assertSame(plan, active.get());
			assertTrue(allText(tab).contains("Pilot active · Pure essence"));

			JButton stop = findButton(tab, "Stop Pilot");
			assertNotNull(stop);
			stop.doClick();
			assertFalse(tab.isPilotActive());
			assertNull(active.get());

			tab.setResponse(response, true, null, () -> { });
			assertTrue(allText(tab).contains("Stale arbitrage data · Pilot prices may mislead"));
			assertTrue(allText(tab).contains("Showing a cached snapshot; prices may no longer be current"));
			response.stale = true;
			tab.setResponse(response, false, null, () -> { });
			assertTrue(allText(tab).contains("The feed marks its market data as stale"));
		});
	}

	private static String allText(Component component)
	{
		List<String> text = new ArrayList<>();
		collectText(component, text);
		return String.join("\n", text);
	}

	private static void collectText(Component component, List<String> text)
	{
		if (component instanceof JLabel)
		{
			text.add(((JLabel) component).getText());
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				collectText(child, text);
			}
		}
	}

	private static JLabel findLabel(Component component, String value)
	{
		if (component instanceof JLabel && value.equals(((JLabel) component).getText()))
		{
			return (JLabel) component;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				JLabel found = findLabel(child, value);
				if (found != null) return found;
			}
		}
		return null;
	}

	private static JButton findButton(Component component, String value)
	{
		if (component instanceof JButton && value.equals(((JButton) component).getText()))
		{
			return (JButton) component;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				JButton found = findButton(child, value);
				if (found != null) return found;
			}
		}
		return null;
	}
}
