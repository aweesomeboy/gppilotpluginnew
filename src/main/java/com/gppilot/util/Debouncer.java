package com.gppilot.util;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class Debouncer
{
	private final ScheduledExecutorService executor;
	private ScheduledFuture<?> pending;

	public Debouncer(ScheduledExecutorService executor)
	{
		this.executor = executor;
	}

	public synchronized void submit(Runnable action, long delay, TimeUnit unit)
	{
		cancel();
		pending = executor.schedule(action, delay, unit);
	}

	public synchronized void cancel()
	{
		if (pending != null)
		{
			pending.cancel(false);
			pending = null;
		}
	}
}
