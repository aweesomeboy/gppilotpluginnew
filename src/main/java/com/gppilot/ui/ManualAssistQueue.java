package com.gppilot.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public final class ManualAssistQueue
{
	private static final int MAX_ITEMS = 25;
	private final List<Item> items = new ArrayList<>();
	private boolean paused;
	private int pinnedItemId = -1;

	public synchronized boolean enqueue(int itemId, String itemName, Double score, Set<Integer> activeOfferIds)
	{
		if (paused || itemId <= 0 || itemName == null || itemName.trim().isEmpty()
			|| (activeOfferIds != null && activeOfferIds.contains(itemId)) || contains(itemId))
		{
			return false;
		}

		double rankingScore = score != null && Double.isFinite(score) ? score : Double.NEGATIVE_INFINITY;
		items.add(new Item(itemId, itemName, rankingScore));
		sort();
		if (items.size() > MAX_ITEMS)
		{
			Item removed = items.remove(items.size() - 1);
			if (removed.itemId == pinnedItemId)
			{
				pinnedItemId = -1;
			}
			return removed.itemId != itemId;
		}
		return true;
	}

	public synchronized void skipCurrent()
	{
		if (!items.isEmpty())
		{
			Item removed = items.remove(0);
			if (removed.itemId == pinnedItemId)
			{
				pinnedItemId = -1;
			}
		}
	}

	public synchronized void togglePinned()
	{
		if (items.isEmpty())
		{
			return;
		}
		pinnedItemId = pinnedItemId == items.get(0).itemId ? -1 : items.get(0).itemId;
		sort();
	}

	public synchronized void setPaused(boolean paused)
	{
		this.paused = paused;
	}

	public synchronized boolean removeActiveItems(Set<Integer> activeOfferIds)
	{
		if (activeOfferIds == null || activeOfferIds.isEmpty())
		{
			return false;
		}
		int previousSize = items.size();
		items.removeIf(item -> activeOfferIds.contains(item.itemId));
		if (pinnedItemId > 0 && activeOfferIds.contains(pinnedItemId))
		{
			pinnedItemId = -1;
		}
		sort();
		return items.size() != previousSize;
	}

	public synchronized void removeItem(int itemId)
	{
		items.removeIf(item -> item.itemId == itemId);
		if (pinnedItemId == itemId)
		{
			pinnedItemId = -1;
		}
		sort();
	}

	public synchronized void consumeCurrent(int itemId)
	{
		if (!items.isEmpty() && items.get(0).itemId == itemId && pinnedItemId != itemId)
		{
			items.remove(0);
			sort();
		}
	}

	public synchronized void clear()
	{
		items.clear();
		pinnedItemId = -1;
		paused = false;
	}

	public synchronized State getState()
	{
		Item current = items.isEmpty() ? null : items.get(0);
		return new State(current, items.size(), current != null && current.itemId == pinnedItemId, paused);
	}

	public synchronized boolean contains(int itemId)
	{
		for (Item item : items)
		{
			if (item.itemId == itemId)
			{
				return true;
			}
		}
		return false;
	}

	private void sort()
	{
		items.sort(Comparator
			.comparing((Item item) -> item.itemId == pinnedItemId ? 0 : 1)
			.thenComparing(Comparator.comparingDouble((Item item) -> item.score).reversed()));
	}

	public static final class Item
	{
		public final int itemId;
		public final String itemName;
		public final double score;

		private Item(int itemId, String itemName, double score)
		{
			this.itemId = itemId;
			this.itemName = itemName;
			this.score = score;
		}
	}

	public static final class State
	{
		public final Item current;
		public final int size;
		public final boolean pinned;
		public final boolean paused;

		private State(Item current, int size, boolean pinned, boolean paused)
		{
			this.current = current;
			this.size = size;
			this.pinned = pinned;
			this.paused = paused;
		}
	}
}
