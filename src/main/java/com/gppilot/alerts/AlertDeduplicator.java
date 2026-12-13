package com.gppilot.alerts;

import com.gppilot.api.dto.AlertItem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

public final class AlertDeduplicator
{
	private static final long EXPIRY_MILLIS = 24L * 60L * 60L * 1000L;
	private final LongSupplier clock;
	private final Map<String, Long> firstSeen = new HashMap<>();
	private final Map<Integer, Long> lastAlerted = new HashMap<>();

	public AlertDeduplicator(LongSupplier clock)
	{
		this.clock = clock;
	}

	public synchronized List<AlertItem> takeNew(List<AlertItem> items, int maxItems, long cooldownMillis)
	{
		long now = clock.getAsLong();
		expire(now);
		List<AlertItem> candidates = new ArrayList<>();
		if (items != null)
		{
			for (AlertItem item : items)
			{
				if (item == null || item.alertKey == null || item.alertKey.isEmpty() || item.id == null)
				{
					continue;
				}
				if (firstSeen.containsKey(item.alertKey))
				{
					continue;
				}
				firstSeen.put(item.alertKey, now);
				Long last = lastAlerted.get(item.id);
				if (last == null || now - last >= cooldownMillis)
				{
					candidates.add(item);
				}
			}
		}
		candidates.sort(Comparator.comparing((AlertItem item) -> item.score,
			Comparator.nullsLast(Comparator.reverseOrder())));
		List<AlertItem> selected = new ArrayList<>();
		for (AlertItem item : candidates)
		{
			if (selected.size() >= maxItems)
			{
				break;
			}
			selected.add(item);
			lastAlerted.put(item.id, now);
		}
		return selected;
	}

	private void expire(long now)
	{
		Iterator<Map.Entry<String, Long>> seen = firstSeen.entrySet().iterator();
		while (seen.hasNext())
		{
			if (now - seen.next().getValue() >= EXPIRY_MILLIS)
			{
				seen.remove();
			}
		}
		Iterator<Map.Entry<Integer, Long>> alerted = lastAlerted.entrySet().iterator();
		while (alerted.hasNext())
		{
			if (now - alerted.next().getValue() >= EXPIRY_MILLIS)
			{
				alerted.remove();
			}
		}
	}
}
