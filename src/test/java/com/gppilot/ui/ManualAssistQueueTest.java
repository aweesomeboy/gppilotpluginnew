package com.gppilot.ui;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ManualAssistQueueTest
{
	@Test
	public void ranksRecommendationsAndKeepsPinnedItemAhead()
	{
		ManualAssistQueue queue = new ManualAssistQueue();
		queue.enqueue(1, "First", 10.0, Collections.emptySet());
		queue.enqueue(2, "Second", 20.0, Collections.emptySet());

		assertEquals(2, queue.getState().current.itemId);
		queue.togglePinned();
		queue.enqueue(3, "Third", 30.0, Collections.emptySet());

		assertEquals(2, queue.getState().current.itemId);
		assertTrue(queue.getState().pinned);
		queue.skipCurrent();
		assertEquals(3, queue.getState().current.itemId);
	}

	@Test
	public void pausesQueueAndRemovesActiveOfferItems()
	{
		ManualAssistQueue queue = new ManualAssistQueue();
		queue.enqueue(1, "First", 10.0, Collections.emptySet());
		queue.enqueue(2, "Second", 20.0, Collections.emptySet());

		Set<Integer> activeOfferIds = new HashSet<>();
		activeOfferIds.add(2);
		assertTrue(queue.removeActiveItems(activeOfferIds));
		assertEquals(1, queue.getState().current.itemId);
		assertFalse(queue.enqueue(2, "Second", 30.0, activeOfferIds));

		queue.setPaused(true);
		assertFalse(queue.enqueue(4, "Fourth", 40.0, Collections.emptySet()));
		assertTrue(queue.getState().paused);
	}

	@Test
	public void capsQueueAndRejectsDuplicateItems()
	{
		ManualAssistQueue queue = new ManualAssistQueue();
		for (int itemId = 1; itemId <= 25; itemId++)
		{
			assertTrue(queue.enqueue(itemId, "Item " + itemId, (double) itemId, Collections.emptySet()));
		}

		assertFalse(queue.enqueue(26, "Item 26", 0.0, Collections.emptySet()));
		assertFalse(queue.enqueue(25, "Duplicate", 100.0, Collections.emptySet()));
		assertEquals(25, queue.getState().size);
		assertEquals(25, queue.getState().current.itemId);
	}

	@Test
	public void consumesSelectedRecommendationUnlessPinned()
	{
		ManualAssistQueue queue = new ManualAssistQueue();
		queue.enqueue(1, "First", 10.0, Collections.emptySet());
		queue.enqueue(2, "Second", 20.0, Collections.emptySet());
		queue.consumeCurrent(2);
		assertEquals(1, queue.getState().current.itemId);

		queue.togglePinned();
		queue.consumeCurrent(1);
		assertEquals(1, queue.getState().current.itemId);
	}
}
