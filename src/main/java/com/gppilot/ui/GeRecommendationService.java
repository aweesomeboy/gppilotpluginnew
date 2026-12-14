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
	private static final long NOT_FOUND_CACHE_TTL_MILLIS = 60_000L;
	static final long REQUEST_DEBOUNCE_MILLIS = 400L;
	static final long MIN_REQUEST_INTERVAL_MILLIS = 1_000L;
	private static final long DEFAULT_RATE_LIMIT_BACKOFF_MILLIS = 30_000L;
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
	private int currentItemId;
	private String currentAction;
	private String currentSide;
	private long requestNotBefore;
	private long nextRequestAt;
	private long rateLimitUntil;
	private boolean requestPending;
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
		long now = clock.getAsLong();
		if (key.equals(currentKey))
		{
			if (snapshot.status == Status.LOADING)
			{
				startPendingRequestIfReady(now);
				return snapshot;
			}
			if (snapshot.expiresAt > now)
			{
				return snapshot;
			}
		}

		cancelActive();
		currentKey = key;
		currentItemId = itemId;
		currentAction = action;
		currentSide = side;
		++sequence;
		requestPending = false;
		CachedRecommendation cached = cache.get(key);
		if (cached != null && cached.expiresAt > now)
		{
			snapshot = cached.status == Status.NOT_FOUND
				? Snapshot.notFound(side, cached.expiresAt)
				: Snapshot.ready(side, cached.response, cached.expiresAt);
			return snapshot;
		}

		if (rateLimitUntil > now)
		{
			requestPending = false;
			snapshot = Snapshot.rateLimited(side, rateLimitUntil);
			return snapshot;
		}

		snapshot = Snapshot.loading(side, Long.MAX_VALUE);
		requestPending = true;
		requestNotBefore = Math.max(now + REQUEST_DEBOUNCE_MILLIS, nextRequestAt);
		startPendingRequestIfReady(now);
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
		currentItemId = 0;
		currentAction = null;
		currentSide = null;
		requestPending = false;
		requestNotBefore = 0;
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
		long now = clock.getAsLong();
		if (result != null && result.getKind() == ApiResult.Kind.RATE_LIMITED)
		{
			long retryAt = result.getRetryAfterMillis();
			if (retryAt <= now)
			{
				retryAt = now + DEFAULT_RATE_LIMIT_BACKOFF_MILLIS;
			}
			rateLimitUntil = Math.max(rateLimitUntil, retryAt);
		}

		if (requestSequence != sequence || !key.equals(currentKey))
		{
			cacheStaleResult(key, itemId, action, result, now);
			if (result != null && result.getKind() == ApiResult.Kind.RATE_LIMITED
				&& requestPending && snapshot.status == Status.LOADING)
			{
				requestPending = false;
				snapshot = Snapshot.rateLimited(currentSide, rateLimitUntil);
			}
			return;
		}
		activeCall = null;
		requestPending = false;
		if (result != null && result.getKind() == ApiResult.Kind.NOT_FOUND)
		{
			long expiresAt = now + NOT_FOUND_CACHE_TTL_MILLIS;
			cache.put(key, CachedRecommendation.notFound(expiresAt));
			snapshot = Snapshot.notFound(side, expiresAt);
			return;
		}
		if (result != null && result.getKind() == ApiResult.Kind.RATE_LIMITED)
		{
			log.debug("GpPilot recommendation rate limited for item {} until {}", itemId, rateLimitUntil);
			snapshot = Snapshot.rateLimited(side, rateLimitUntil);
			return;
		}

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
			snapshot = Snapshot.unavailable(side, now + 15_000L);
			return;
		}
		long expiresAt = now + CACHE_TTL_MILLIS;
		cache.put(key, CachedRecommendation.ready(response, expiresAt));
		snapshot = Snapshot.ready(side, response, expiresAt);
	}

	private void startPendingRequestIfReady(long now)
	{
		if (!requestPending || snapshot.status != Status.LOADING)
		{
			return;
		}
		if (rateLimitUntil > now)
		{
			requestPending = false;
			snapshot = Snapshot.rateLimited(currentSide, rateLimitUntil);
			return;
		}
		if (now < requestNotBefore || now < nextRequestAt)
		{
			return;
		}

		requestPending = false;
		nextRequestAt = now + MIN_REQUEST_INTERVAL_MILLIS;
		String key = currentKey;
		int itemId = currentItemId;
		String action = currentAction;
		String side = currentSide;
		long requestSequence = sequence;
		Cancelable newCall = requester.fetch(itemId, action,
			result -> complete(requestSequence, key, itemId, action, side, result));
		if (requestSequence == sequence && key.equals(currentKey) && snapshot.status == Status.LOADING)
		{
			activeCall = newCall;
		}
	}

	private void cacheStaleResult(String key, int itemId, String action,
		ApiResult<RecommendationResponse> result, long now)
	{
		if (result == null)
		{
			return;
		}
		if (result.getKind() == ApiResult.Kind.NOT_FOUND)
		{
			cache.put(key, CachedRecommendation.notFound(now + NOT_FOUND_CACHE_TTL_MILLIS));
			return;
		}
		RecommendationResponse response = result.isSuccess() ? result.getValue() : null;
		if (isValidResponse(response, itemId, action))
		{
			cache.put(key, CachedRecommendation.ready(response, now + CACHE_TTL_MILLIS));
		}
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
		IDLE, LOADING, READY, NOT_FOUND, RATE_LIMITED, UNAVAILABLE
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

		private static Snapshot notFound(String side, long expiresAt)
		{
			return new Snapshot(Status.NOT_FOUND, side, null, expiresAt);
		}

		private static Snapshot rateLimited(String side, long retryAt)
		{
			return new Snapshot(Status.RATE_LIMITED, side, null, retryAt);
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
		private final Status status;
		private final RecommendationResponse response;
		private final long expiresAt;

		private CachedRecommendation(Status status, RecommendationResponse response, long expiresAt)
		{
			this.status = status;
			this.response = response;
			this.expiresAt = expiresAt;
		}

		private static CachedRecommendation ready(RecommendationResponse response, long expiresAt)
		{
			return new CachedRecommendation(Status.READY, response, expiresAt);
		}

		private static CachedRecommendation notFound(long expiresAt)
		{
			return new CachedRecommendation(Status.NOT_FOUND, null, expiresAt);
		}
	}
}
