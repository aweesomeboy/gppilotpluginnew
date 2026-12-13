package com.gppilot.alerts;

import com.gppilot.api.dto.AlertItem;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class AlertDeduplicatorTest
{
	@Test
	public void deduplicatesKeysHonorsCooldownAndChoosesHighestScores()
	{
		long[] now = {1_000_000L};
		AlertDeduplicator deduplicator = new AlertDeduplicator(() -> now[0]);
		AlertItem first = alert("a", 1, 10);
		AlertItem second = alert("b", 2, 80);
		List<AlertItem> chosen = deduplicator.takeNew(Arrays.asList(first, second), 1, 30 * 60_000L);
		assertEquals(1, chosen.size());
		assertEquals("b", chosen.get(0).alertKey);

		assertTrue(deduplicator.takeNew(Arrays.asList(second), 3, 30 * 60_000L).isEmpty());
		assertTrue(deduplicator.takeNew(Arrays.asList(alert("c", 2, 90)), 3, 30 * 60_000L).isEmpty());
		now[0] += 31 * 60_000L;
		assertEquals(1, deduplicator.takeNew(Arrays.asList(alert("d", 2, 90)), 3, 30 * 60_000L).size());
	}

	private static AlertItem alert(String key, int id, double score)
	{
		AlertItem item = new AlertItem();
		item.alertKey = key;
		item.id = id;
		item.score = score;
		return item;
	}
}
