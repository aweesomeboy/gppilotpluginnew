package com.gppilot.slots;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class SlotTransitionTrackerTest
{
	@Test
	public void baselinesSilentlyAndNotifiesOncePerStatusTransition()
	{
		SlotTransitionTracker tracker = new SlotTransitionTracker();
		assertTrue(tracker.update(status(SlotStatus.Kind.COMPETITIVE), 1_000, 10).isEmpty());
		assertEquals(1, tracker.update(status(SlotStatus.Kind.OUTBID), 2_000, 10).size());
		assertTrue(tracker.update(status(SlotStatus.Kind.OUTBID), 3_000, 10).isEmpty());
		assertTrue(tracker.update(status(SlotStatus.Kind.COMPETITIVE), 4_000, 10).isEmpty());
		assertEquals(1, tracker.update(status(SlotStatus.Kind.OUTBID), 5_000, 10).size());
	}

	@Test
	public void appliesCooldownAndTracksFirstMovedWarning()
	{
		SlotTransitionTracker tracker = new SlotTransitionTracker();
		tracker.update(status(SlotStatus.Kind.COMPETITIVE), 1_000, 10_000);
		assertEquals(1, tracker.update(status(new SlotStatus(SlotStatus.Kind.COMPETITIVE, 1, 100L,
			100L, 4.0, "Market moved", "Competitive")), 2_000, 10_000).size());
		assertTrue(tracker.update(status(new SlotStatus(SlotStatus.Kind.COMPETITIVE, 1, 100L,
			100L, 4.0, "Market moved", "Competitive")), 3_000, 10_000).isEmpty());
		assertTrue(tracker.update(status(SlotStatus.Kind.OUTBID), 4_000, 10_000).isEmpty());
	}

	@Test
	public void combinesTransitionsAcrossSlots()
	{
		SlotTransitionTracker tracker = new SlotTransitionTracker();
		Map<Integer, SlotStatus> baseline = new HashMap<>();
		baseline.put(0, new SlotStatus(SlotStatus.Kind.COMPETITIVE, 1, null, null, null, null, "Competitive"));
		baseline.put(1, new SlotStatus(SlotStatus.Kind.COMPETITIVE, 1, null, null, null, null, "Competitive"));
		assertTrue(tracker.update(baseline, 1_000, 10).isEmpty());

		Map<Integer, SlotStatus> changed = new HashMap<>();
		changed.put(0, new SlotStatus(SlotStatus.Kind.OUTBID, 1, null, null, null, null, "Outbid"));
		changed.put(1, new SlotStatus(SlotStatus.Kind.UNDERCUT, 1, null, null, null, null, "Undercut"));
		assertEquals(2, tracker.update(changed, 2_000, 10).size());
	}

	private static Map<Integer, SlotStatus> status(SlotStatus.Kind kind)
	{
		return status(new SlotStatus(kind, 1, null, null, null, null, kind.name()));
	}

	private static Map<Integer, SlotStatus> status(SlotStatus value)
	{
		return Collections.singletonMap(0, value);
	}
}
