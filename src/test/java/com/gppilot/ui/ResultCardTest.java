package com.gppilot.ui;

import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.AlertItem;
import com.gppilot.api.dto.FlipItem;
import com.gppilot.api.dto.FluxItem;
import com.gppilot.util.Format;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Point;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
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
	public void expandedGrandExchangeButtonSearchesTheSelectedCardItem()
	{
		FlipItem item = new FlipItem();
		item.id = 4587;
		item.name = "Dragon scimitar";
		AtomicReference<String> selectedItem = new AtomicReference<>();
		ResultCard card = new ResultCard(item, GpPilotClient.Tab.FLIPS, new GpPilotTheme(),
			null, null, 0, false, null, (id, name) -> selectedItem.set(id + ":" + name), ignored -> { });
		card.setExpanded(true);

		JButton search = findButton(card, "Search on Grand Exchange");
		assertNotNull(search);
		search.doClick();

		assertEquals("4587:Dragon scimitar", selectedItem.get());
	}

	@Test
	public void expandedFluxCardAllocatesEnoughHeightForAllDetails()
	{
		ResultCard card = new ResultCard(fluxItem(), GpPilotClient.Tab.FLUX, new GpPilotTheme(),
			null, 0, false, null, ignored -> { });
		card.setExpanded(true);

		Dimension detailsSize = card.getComponent(1).getPreferredSize();
		Insets insets = card.getInsets();
		assertTrue("Expanded details must fit inside the card",
			card.getPreferredSize().height >= detailsSize.height + insets.top + insets.bottom);
	}

	@Test
	public void fluxCardDisplaysBuyLimitInSummaryAndExpandedDetails()
	{
		FluxItem item = fluxItem();
		item.buyLimit4h = 13_000L;
		item.volume24h = 3_820L;
		ResultCard card = new ResultCard(item, GpPilotClient.Tab.FLUX, new GpPilotTheme(),
			null, 0, false, null, ignored -> { });

		assertNotNull(findLabel(card, "Limit " + Format.shortNumber(item.buyLimit4h)
			+ " · Vol " + Format.shortNumber(item.volume24h)));

		card.setExpanded(true);
		assertNotNull(findLabel(card, "Buy limit"));
		assertNotNull(findLabel(card, Format.exactNumber(item.buyLimit4h)));
	}

	@Test
	public void expandedPriceValuesStayWithinTheNarrowPanelWidth()
	{
		ResultCard card = new ResultCard(fluxItem(), GpPilotClient.Tab.FLUX, new GpPilotTheme(),
			null, 0, false, null, ignored -> { });
		card.setExpanded(true);
		assertTrue("Card width should be supplied by the panel instead of overflowing",
			card.getPreferredSize().width < 1000);

		card.setSize(225, card.getPreferredSize().height);
		layoutChildren(card);
		JLabel buyPrice = findLabel(card, "100 gp");
		assertNotNull(buyPrice);
		Point location = SwingUtilities.convertPoint(buyPrice.getParent(), buyPrice.getLocation(), card);
		assertTrue("Expanded price value should remain inside the visible card",
			location.x + buyPrice.getWidth() <= card.getWidth());
	}

	@Test
	public void signalBadgeDoesNotShowRedundantTooltip()
	{
		FlipItem item = new FlipItem();
		item.name = "Example";
		item.signal = "dump";
		ResultCard card = new ResultCard(item, GpPilotClient.Tab.FLIPS, new GpPilotTheme(),
			null, 0, false, null, ignored -> { });

		JLabel badge = findLabel(card, "DUMP");
		assertNotNull(badge);
		assertNull("The badge text is already visible; its tooltip obscures nearby cards",
			badge.getToolTipText());
	}

	@Test
	public void alertReasonIsEllipsizedInsteadOfOverlappingFollowingCards()
	{
		AlertItem item = new AlertItem();
		item.name = "Orange";
		item.reason = "Observed dump signal with unusually high recent volume";
		ResultCard card = new ResultCard(item, GpPilotClient.Tab.ALERTS, new GpPilotTheme(),
			null, 0, false, null, ignored -> { });

		JLabel reason = findLabelWithTooltip(card, item.reason);
		assertNotNull(reason);
		assertEquals(item.reason, reason.getToolTipText());
		assertFalse("A plain single-line label prevents wrapped reason text from spilling into the next card",
			reason.getText().startsWith("<html>"));
	}

	@Test
	public void fluxSignalBadgesStayInsideCardWhenMetadataWrapsAtSidebarWidth()
	{
		for (String signal : new String[]{"dump", "pump"})
		{
			FluxItem item = fluxItem();
			item.name = "Sunlight antelope";
			item.signal = signal;
			item.confidence = 91;
			item.buyLimit4h = 13_000L;
			item.volume24h = 3_820L;
			ResultCard card = new ResultCard(item, GpPilotClient.Tab.FLUX, new GpPilotTheme(),
				null, 0, false, null, ignored -> { });

			card.setSize(225, card.getPreferredSize().height);
			layoutChildren(card);
			JLabel badge = findLabel(card, signal.toUpperCase(java.util.Locale.ROOT));
			assertNotNull(badge);
			Point location = SwingUtilities.convertPoint(badge.getParent(), badge.getLocation(), card);
			assertTrue(signal + " badge must not be clipped by the card",
				location.y + badge.getHeight() <= card.getHeight());
		}
	}

	private static FluxItem fluxItem()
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
		return item;
	}

	private static JLabel findLabel(Container parent, String text)
	{
		for (Component child : parent.getComponents())
		{
			if (child instanceof JLabel && text.equals(((JLabel) child).getText()))
			{
				return (JLabel) child;
			}
			if (child instanceof Container)
			{
				JLabel label = findLabel((Container) child, text);
				if (label != null) return label;
			}
		}
		return null;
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

	private static JLabel findLabelWithTooltip(Container parent, String tooltip)
	{
		for (Component child : parent.getComponents())
		{
			if (child instanceof JLabel && tooltip.equals(((JLabel) child).getToolTipText()))
			{
				return (JLabel) child;
			}
			if (child instanceof Container)
			{
				JLabel label = findLabelWithTooltip((Container) child, tooltip);
				if (label != null) return label;
			}
		}
		return null;
	}

	private static void layoutChildren(Container parent)
	{
		parent.doLayout();
		for (Component child : parent.getComponents())
		{
			if (child instanceof Container) layoutChildren((Container) child);
		}
	}
}
