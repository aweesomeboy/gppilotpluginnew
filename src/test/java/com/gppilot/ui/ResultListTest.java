package com.gppilot.ui;

import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.FlipItem;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JScrollPane;
import org.junit.Test;
import static org.junit.Assert.*;

public class ResultListTest
{
	@Test
	public void fiftyCardsProduceAVerticallyScrollableViewport()
	{
		ResultList resultList = createResultList();
		List<FlipItem> items = fiftyItems();
		resultList.render(items, 0, Collections.emptySet(), false, true);
		resultList.setSize(225, 360);
		layoutChildren(resultList);

		JScrollPane scrollPane = resultList.getScrollPane();
		assertTrue("The list must scroll beyond the first visible cards",
			scrollPane.getVerticalScrollBar().getMaximum()
				> scrollPane.getVerticalScrollBar().getVisibleAmount());
	}

	@Test
	public void reachingTheBottomRequestsTheNextPageOnce()
	{
		ResultList resultList = createResultList();
		List<FlipItem> items = fiftyItems();
		AtomicInteger loadRequests = new AtomicInteger();
		resultList.setLoadMoreAction(() -> {
			loadRequests.incrementAndGet();
			resultList.setLoading(true);
		});
		resultList.render(items, 0, Collections.emptySet(), false, true);
		resultList.setSize(225, 360);
		layoutChildren(resultList);

		javax.swing.JScrollBar scrollbar = resultList.getScrollPane().getVerticalScrollBar();
		scrollbar.setValue(scrollbar.getMaximum() - scrollbar.getVisibleAmount());
		scrollbar.setValue(scrollbar.getValue() - 16);

		assertEquals("Scrolling at the end should request one page without duplicating it while loading",
			1, loadRequests.get());
	}

	@Test
	public void startingANewQueryResetsTheListToTheTop()
	{
		ResultList resultList = createResultList();
		resultList.render(fiftyItems(), 0, Collections.emptySet(), false, true);
		resultList.setSize(225, 360);
		layoutChildren(resultList);
		resultList.setLoading(true);

		javax.swing.JScrollBar scrollbar = resultList.getScrollPane().getVerticalScrollBar();
		scrollbar.setValue(scrollbar.getMaximum() - scrollbar.getVisibleAmount());
		assertTrue(scrollbar.getValue() > 0);

		resultList.showSkeletons();

		assertEquals("A changed filter should start at the beginning of the new list", 0, scrollbar.getValue());
	}

	private static ResultList createResultList()
	{
		return new ResultList(GpPilotClient.Tab.FLIPS, new GpPilotTheme(), null, (itemId, include) -> { });
	}

	private static List<FlipItem> fiftyItems()
	{
		List<FlipItem> items = new ArrayList<>();
		for (int i = 1; i <= 50; i++)
		{
			FlipItem item = new FlipItem();
			item.id = i;
			item.name = "Item " + i;
			items.add(item);
		}
		return items;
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
