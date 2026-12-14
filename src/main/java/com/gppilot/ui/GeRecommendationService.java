package com.gppilot.ui;

import com.gppilot.api.ApiResult;
import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.RecommendationResponse;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import okhttp3.Call;

public final class GeRecommendationService
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GeRecommendationService.class);
	private static final long CACHE_TTL_MILLIS = 60_000L;
	private static final int MAX_CACHE_ENTRIES = 32;

	private final Requester requester;
	private final LongSupplier clock;
	private final Map<String, CachedRecommendation> cache = new LinkedHashMap<String, CachedRecommendation>(16, .75f, true)
	{
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, CachedRecommendation> eldest)
		{
			return size() > MAX_CACHE_ENTRIES;
		}
	};
	private long sequence;
	private String currentKey;
	private Cancelable activeCall;
	private volatile Snapshot snapshot = Snapshot.idle();

	public GeRecommendationService(GpPilotClient api)
	{
		this((itemId, action, callback) -> {
			Call call = api.fetchRecommendation(itemId, action, callback);
			return call::cancel;
		}, System::currentTimeMillis);
	}

	GeRecommendationService(Requester requester, LongSupplier clock)
	{
		this.requester = requester;
		this.clock = clock;
	}

	public synchronized Snapshot select(boolean enabled, int itemId, String side)
	{
		if (!enabled || itemId <= 0 || (!"BUY".equals(side) && !"SELL".equals(side)))
		{
			clear();
			return snapshot;
		}

		String action = side.toLowerCase(Locale.ROOT);
		String key = itemId + ":" + action;
		if (key.equals(currentKey) && snapshot.expiresAt > clock.getAsLong())
		{
			return snapshot;
		}

		cancelActive();
		currentKey = key;
		long requestSequence = ++sequence;
		CachedRecommendation cached = cache.get(key);
		long now = clock.getAsLong();
		if (cached != null && cached.expiresAt > now)
		{
			snapshot = Snapshot.ready(side, cached.response, cached.expiresAt);
			return snapshot;
		}

		snapshot = Snapshot.loading(side, Long.MAX_VALUE);
		Cancelable newCall = requester.fetch(itemId, action,
			result -> complete(requestSequence, key, itemId, action, side, result));
		if (requestSequence == sequence && key.equals(currentKey) && snapshot.status == Status.LOADING)
		{
			activeCall = newCall;
		}
		return snapshot;
	}

	public Snapshot getSnapshot()
	{
		return snapshot;
	}

	public synchronized void clear()
	{
		if (currentKey == null && snapshot.status == Status.IDLE)
		{
			return;
		}
		sequence++;
		currentKey = null;
		cancelActive();
		snapshot = Snapshot.idle();
	}

	public void close()
	{
		clear();
	}

	private synchronized void complete(long requestSequence, String key, int itemId, String action, String side,
		ApiResult<RecommendationResponse> result)
	{
		if (requestSequence != sequence || !key.equals(currentKey))
		{
			return;
		}
		activeCall = null;
		RecommendationResponse response = result == null || !result.isSuccess() ? null : result.getValue();
		if (!isValidResponse(response, itemId, action))
		{
			if (result == null || !result.isSuccess())
			{
				log.debug("GpPilot recommendation unavailable: {}",
					result == null ? "empty response" : result.getKind(),
					result == null ? null : result.getError());
			}
			else
			{
				log.debug("GpPilot returned a mismatched or invalid recommendation for item {}", itemId);
			}
			snapshot = Snapshot.unavailable(side, clock.getAsLong() + 15_000L);
			return;
		}
		long expiresAt = clock.getAsLong() + CACHE_TTL_MILLIS;
		cache.put(key, new CachedRecommendation(response, expiresAt));
		snapshot = Snapshot.ready(side, response, expiresAt);
	}

	private static boolean isValidResponse(RecommendationResponse response, int itemId, String action)
	{
		if (response == null || response.itemId == null || response.itemId != itemId
			|| !action.equals(response.action) || response.priceUpdatedAt == null
			|| response.signal == null || response.recommendation == null
			|| response.recommendation.trim().isEmpty() || response.recommendation.length() > 240)
		{
			return false;
		}
		if (!"favorable".equals(response.signal) && !"caution".equals(response.signal)
			&& !"avoid".equals(response.signal) && !"hold".equals(response.signal))
		{
			return false;
		}
		try
		{
			Instant.parse(response.priceUpdatedAt);
			return true;
		}
		catch (DateTimeParseException e)
		{
			return false;
		}
	}

	private void cancelActive()
	{
		if (activeCall != null)
		{
			activeCall.cancel();
			activeCall = null;
		}
	}

	enum Status
	{
		IDLE, LOADING, READY, UNAVAILABLE
	}

	static final class Snapshot
	{
		final Status status;
		final String side;
		final RecommendationResponse response;
		final long expiresAt;

		private Snapshot(Status status, String side, RecommendationResponse response, long expiresAt)
		{
			this.status = status;
			this.side = side;
			this.response = response;
			this.expiresAt = expiresAt;
		}

		private static Snapshot idle()
		{
			return new Snapshot(Status.IDLE, null, null, 0);
		}

		private static Snapshot loading(String side, long expiresAt)
		{
			return new Snapshot(Status.LOADING, side, null, expiresAt);
		}

		private static Snapshot unavailable(String side, long retryAt)
		{
			return new Snapshot(Status.UNAVAILABLE, side, null, retryAt);
		}

		private static Snapshot ready(String side, RecommendationResponse response, long expiresAt)
		{
			return new Snapshot(Status.READY, side, response, expiresAt);
		}
	}

	interface Requester
	{
		Cancelable fetch(int itemId, String action, Consumer<ApiResult<RecommendationResponse>> callback);
	}

	interface Cancelable
	{
		void cancel();
	}

	private static final class CachedRecommendation
	{
		private final RecommendationResponse response;
		private final long expiresAt;

		private CachedRecommendation(RecommendationResponse response, long expiresAt)
		{
			this.response = response;
			this.expiresAt = expiresAt;
		}
	}
}
