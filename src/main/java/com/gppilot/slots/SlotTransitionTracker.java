package com.gppilot.slots;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SlotTransitionTracker
{
	private final Map<Integer, Previous> previous = new HashMap<>();
	private final Map<Integer, Long> lastNotified = new HashMap<>();

	public synchronized List<Transition> update(Map<Integer, SlotStatus> statuses, long nowMillis,
		long cooldownMillis)
	{
		List<Transition> transitions = new ArrayList<>();
		for (Map.Entry<Integer, SlotStatus> entry : statuses.entrySet())
		{
			int slot = entry.getKey();
			SlotStatus status = entry.getValue();
			Previous old = previous.put(slot, new Previous(status.kind, status.moveWarning != null));
			if (old == null) continue;

			SlotStatus.Kind eventKind = null;
			if (old.kind != status.kind && notifiable(status.kind))
			{
				eventKind = status.kind;
			}
			else if (!old.moved && status.moveWarning != null)
			{
				eventKind = status.kind;
			}
			if (eventKind == null) continue;

			Long last = lastNotified.get(slot);
			if (last == null || nowMillis - last >= cooldownMillis)
			{
				lastNotified.put(slot, nowMillis);
				transitions.add(new Transition(slot, eventKind, status, eventKind == status.kind
					&& old.moved == false && status.moveWarning != null
					&& old.kind == status.kind));
			}
		}
		previous.keySet().retainAll(statuses.keySet());
		lastNotified.keySet().retainAll(statuses.keySet());
		transitions.sort(Comparator.comparingInt(transition -> transition.slot));
		return transitions;
	}

	public synchronized void clear()
	{
		previous.clear();
		lastNotified.clear();
	}

	public synchronized void clear(int slot)
	{
		previous.remove(slot);
		lastNotified.remove(slot);
	}

	private static boolean notifiable(SlotStatus.Kind kind)
	{
		return kind == SlotStatus.Kind.OUTBID || kind == SlotStatus.Kind.UNDERCUT
			|| kind == SlotStatus.Kind.OVERPAYING || kind == SlotStatus.Kind.UNDERPRICED
			|| kind == SlotStatus.Kind.COMPLETE;
	}

	public static final class Transition
	{
		public final int slot;
		public final SlotStatus.Kind kind;
		public final SlotStatus status;
		public final boolean marketMoved;

		private Transition(int slot, SlotStatus.Kind kind, SlotStatus status, boolean marketMoved)
		{
			this.slot = slot;
			this.kind = kind;
			this.status = status;
			this.marketMoved = marketMoved;
		}
	}

	private static final class Previous
	{
		private final SlotStatus.Kind kind;
		private final boolean moved;

		private Previous(SlotStatus.Kind kind, boolean moved)
		{
			this.kind = kind;
			this.moved = moved;
		}
	}
}
