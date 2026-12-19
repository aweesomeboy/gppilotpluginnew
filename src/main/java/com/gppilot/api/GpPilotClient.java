package com.gppilot.api;

import com.gppilot.api.dto.AlertResponse;
import com.gppilot.api.dto.ApiErrorBody;
import com.gppilot.api.dto.PageResponse;
import com.gppilot.api.dto.PriceResponse;
import com.gppilot.api.dto.RecommendationResponse;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.lang.reflect.Type;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

public final class GpPilotClient
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GpPilotClient.class);
	public static final String BASE_URL = "https://gppilot.lovable.app/api/public";
	static final long CACHE_TTL_MILLIS = 60_000L;
	static final long ALERT_CACHE_TTL_MILLIS = 5_000L;
	static final int MAX_CACHE_ENTRIES = 50;
	private static final int MAX_RECOMMENDATION_RESPONSE_BYTES = 4096;
	private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

	public enum Tab
	{
		FLIPS, ALCH, FLUX, SLOTS, ALERTS
	}

	private static final Map<String, Set<String>> ENUMS = new LinkedHashMap<>();
	private static final Map<String, Set<String>> PARAMS = new LinkedHashMap<>();
	private static final Set<String> INTEGER_PARAMS = set("cash", "limit", "offset", "minVolume", "maxVolume",
		"minPrice", "maxPrice", "minProfit", "maxProfit", "minLimit", "maxLimit", "minConfidence",
		"maxConfidence", "minRecentVolume", "maxRecentVolume");

	static
	{
		ENUMS.put("category", set("all", "high-volume", "high-roi", "dump", "pump", "safe-stable", "quick-scalps"));
		ENUMS.put("flipsort", set("name", "potential", "profit", "roi", "volume", "low", "limit", "confidence", "momentum", "volumeSpike", "fluxChange"));
		ENUMS.put("alchcategory", set("all", "high-volume", "high-roi", "quick-scalps"));
		ENUMS.put("alchsort", set("name", "buyPrice", "highalch", "alchCost", "alchProfit", "alchRoi", "alchHourly", "limit", "alchLimitProfit", "quantity", "volume", "lastTrade"));
		ENUMS.put("radar", set("all", "dump", "pump"));
		ENUMS.put("fluxsort", set("name", "high", "low", "fluxChange", "momentum", "recentVolume", "volumeSpike", "volume", "confidence", "lastTrade"));
		ENUMS.put("direction", set("asc", "desc"));
		ENUMS.put("risk", set("conservative", "balanced", "aggressive"));
		ENUMS.put("membership", set("all", "p2p", "f2p"));
		ENUMS.put("mode", set("instant", "patient"));
		ENUMS.put("types", set("flip", "alch", "dump", "pump"));
		PARAMS.put("flips", set("category", "sort", "direction", "cash", "risk", "membership", "profitable", "q",
			"minVolume", "maxVolume", "minPrice", "maxPrice", "minProfit", "maxProfit", "minRoi", "maxRoi",
			"minLimit", "maxLimit", "minConfidence", "maxConfidence", "limit", "offset"));
		PARAMS.put("alch", set("category", "sort", "direction", "cash", "membership", "mode", "profitable", "q",
			"minVolume", "maxVolume", "minPrice", "maxPrice", "minProfit", "maxProfit", "minRoi", "maxRoi",
			"minHourly", "maxHourly", "minLimit", "maxLimit", "limit", "offset"));
		PARAMS.put("flux", set("radar", "sort", "direction", "cash", "membership", "q", "minChange", "maxChange",
			"minSpike", "maxSpike", "minRecentVolume", "maxRecentVolume", "minConfidence", "maxConfidence",
			"minMomentum", "maxMomentum", "limit", "offset"));
		PARAMS.put("alerts", set("types", "cash", "membership", "risk", "q", "limit", "minProfit", "minConfidence",
			"minLimit", "minBudgetedProfit", "minSpike", "minRoi", "maxRoi", "minVolume", "maxVolume",
			"minPrice", "maxPrice", "minChange", "maxChange", "include", "exclude"));
		PARAMS.put("prices", set("ids"));
	}

	private final OkHttpClient client;
	private final Gson gson;
	private final String baseUrl;
	private final LongSupplier clock;
	private final Map<Tab, AtomicLong> sequences = new EnumMap<>(Tab.class);
	private final Map<Tab, Subscription> subscriptions = new EnumMap<>(Tab.class);
	private final Map<Tab, BatchRequest> batchRequests = new EnumMap<>(Tab.class);
	private final Map<String, InFlight> inFlight = new HashMap<>();
	private final LinkedHashMap<String, CachedResponse> responseCache = new LinkedHashMap<>(16, .75f, true);

	public GpPilotClient(OkHttpClient client, Gson gson)
	{
		this(client, gson, BASE_URL, System::currentTimeMillis);
	}

	GpPilotClient(OkHttpClient client, Gson gson, String baseUrl)
	{
		this(client, gson, baseUrl, System::currentTimeMillis);
	}

	GpPilotClient(OkHttpClient client, Gson gson, String baseUrl, LongSupplier clock)
	{
		this.client = client;
		this.gson = gson;
		this.baseUrl = baseUrl;
		this.clock = clock;
		for (Tab tab : Tab.values())
		{
			sequences.put(tab, new AtomicLong());
		}
	}

	public HttpUrl buildUrl(String endpoint, Map<String, ?> parameters)
	{
		Set<String> allowed = PARAMS.get(endpoint);
		if (allowed == null)
		{
			throw new IllegalArgumentException("Unknown GpPilot endpoint");
		}
		HttpUrl base = HttpUrl.parse(baseUrl);
		if (base == null)
		{
			throw new IllegalArgumentException("Invalid GpPilot base URL");
		}
		HttpUrl.Builder builder = base.newBuilder().addPathSegment(endpoint);
		for (String key : new TreeSet<>(parameters.keySet()))
		{
			Object raw = parameters.get(key);
			if (!allowed.contains(key) || raw == null)
			{
				continue;
			}
			String value = normalize(endpoint, key, String.valueOf(raw));
			if (value != null && !value.isEmpty())
			{
				builder.addQueryParameter(key, value);
			}
		}
		return builder.build();
	}

	public <T> void fetchPage(Tab tab, String endpoint, Map<String, ?> parameters, Class<T> itemClass,
		Consumer<ApiResult<PageResponse<T>>> callback)
	{
		Type type = TypeToken.getParameterized(PageResponse.class, itemClass).getType();
		fetch(tab, endpoint, parameters, type, callback);
	}

	public <T> void fetchPageBatch(Tab tab, String endpoint, List<Map<String, ?>> parameterVariants,
		Class<T> itemClass, Consumer<ApiResult<List<PageResponse<T>>>> callback)
	{
		if (parameterVariants == null || parameterVariants.isEmpty() || parameterVariants.size() > 25)
		{
			throw new IllegalArgumentException("Page batches require 1 to 25 parameter variants");
		}

		AtomicLong sequence = sequences.get(tab);
		long requestSequence = sequence.incrementAndGet();
		BatchRequest batch = new BatchRequest();
		synchronized (this)
		{
			Subscription previous = subscriptions.remove(tab);
			if (previous != null) detach(previous);
			BatchRequest previousBatch = batchRequests.remove(tab);
			if (previousBatch != null) previousBatch.cancel();
			batchRequests.put(tab, batch);
		}

		Type type = TypeToken.getParameterized(PageResponse.class, itemClass).getType();
		List<CompletableFuture<ApiResult<PageResponse<T>>>> requests = new ArrayList<>();
		Set<String> requestUrls = new LinkedHashSet<>();
		for (Map<String, ?> parameters : parameterVariants)
		{
			HttpUrl url = buildUrl(endpoint, parameters);
			if (requestUrls.add(url.toString()))
			{
				requests.add(fetchBatchPage(url, type, endpoint, batch));
			}
		}

		CompletableFuture<?>[] requestArray = requests.toArray(new CompletableFuture<?>[0]);
		CompletableFuture.allOf(requestArray).whenComplete((ignored, failure) -> {
			if (failure != null)
			{
				deliverBatch(tab, requestSequence, batch, callback, ApiResult.networkError(failure));
				return;
			}

			List<PageResponse<T>> pages = new ArrayList<>();
			boolean allCached = true;
			boolean staleCache = false;
			for (CompletableFuture<ApiResult<PageResponse<T>>> request : requests)
			{
				ApiResult<PageResponse<T>> result = request.join();
				if (!result.isSuccess())
				{
					deliverBatch(tab, requestSequence, batch, callback, cast(result));
					return;
				}
				pages.add(result.getValue());
				allCached &= result.isCached();
				staleCache |= result.isStaleCache();
			}

			ApiResult<List<PageResponse<T>>> result = allCached || staleCache
				? ApiResult.cached(pages, staleCache) : ApiResult.success(pages);
			deliverBatch(tab, requestSequence, batch, callback, result);
		});
	}

	public void fetchAlerts(Map<String, ?> parameters, Consumer<ApiResult<AlertResponse>> callback)
	{
		fetch(Tab.ALERTS, "alerts", parameters, AlertResponse.class, callback);
	}

	public void fetchPrices(Set<Integer> ids, Consumer<ApiResult<PriceResponse>> callback)
	{
		if (ids == null || ids.isEmpty() || ids.size() > 50 || ids.stream().anyMatch(id -> id == null || id <= 0))
		{
			throw new IllegalArgumentException("Price requests require 1 to 50 positive item IDs");
		}
		List<String> values = new ArrayList<>();
		for (Integer id : new TreeSet<>(ids)) values.add(id.toString());
		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("ids", String.join(",", values));
		fetch(Tab.SLOTS, "prices", parameters, PriceResponse.class, callback);
	}

	public Call fetchRecommendation(int itemId, String action,
		Consumer<ApiResult<RecommendationResponse>> callback)
	{
		if (itemId <= 0 || !("buy".equalsIgnoreCase(action) || "sell".equalsIgnoreCase(action)))
		{
			throw new IllegalArgumentException("Recommendations require a positive item ID and buy or sell action");
		}
		HttpUrl base = HttpUrl.parse(baseUrl);
		if (base == null)
		{
			throw new IllegalArgumentException("Invalid GpPilot base URL");
		}

		String normalizedAction = action.toLowerCase(Locale.ROOT);
		String requestJson = gson.toJson(new RecommendationRequest(itemId, normalizedAction));
		Request request = new Request.Builder()
			.url(base.newBuilder().addPathSegment("recommendation").build())
			.post(RequestBody.create(JSON, requestJson))
			.header("Accept", "application/json")
			.build();
		Call call = client.newCall(request);
		call.timeout().timeout(12, TimeUnit.SECONDS);
		call.enqueue(new Callback()
		{
			@Override
			public void onFailure(Call failedCall, IOException e)
			{
				deliverRecommendation(callback, ApiResult.networkError(e));
			}

			@Override
			public void onResponse(Call responseCall, Response response)
			{
				try (Response closeableResponse = response)
				{
					int code = closeableResponse.code();
					if (code == 429)
					{
						deliverRecommendation(callback,
							ApiResult.rateLimited(parseRetryAfter(closeableResponse.header("Retry-After"))));
						return;
					}
					if (code == 400)
					{
						deliverRecommendation(callback, ApiResult.badRequest(Collections.emptyList()));
						return;
					}
					if (code == 404)
					{
						deliverRecommendation(callback, ApiResult.notFound());
						return;
					}
					if (code >= 500)
					{
						deliverRecommendation(callback, ApiResult.unavailable());
						return;
					}
					if (!closeableResponse.isSuccessful())
					{
						deliverRecommendation(callback,
							ApiResult.networkError(new IOException("GpPilot returned HTTP " + code)));
						return;
					}

					ResponseBody responseBody = closeableResponse.body();
					if (responseBody == null || responseBody.contentLength() > MAX_RECOMMENDATION_RESPONSE_BYTES)
					{
						deliverRecommendation(callback,
							ApiResult.networkError(new IOException("GpPilot returned an oversized recommendation")));
						return;
					}
					byte[] bytes = responseBody.byteStream().readNBytes(MAX_RECOMMENDATION_RESPONSE_BYTES + 1);
					if (bytes.length > MAX_RECOMMENDATION_RESPONSE_BYTES)
					{
						deliverRecommendation(callback,
							ApiResult.networkError(new IOException("GpPilot returned an oversized recommendation")));
						return;
					}
					RecommendationResponse result = gson.fromJson(
						new String(bytes, StandardCharsets.UTF_8), RecommendationResponse.class);
					String invalidReason = recommendationValidationError(result, itemId, normalizedAction);
					if (invalidReason != null)
					{
						log.debug("GpPilot returned an invalid recommendation for item {}: {}", itemId, invalidReason);
						deliverRecommendation(callback,
							ApiResult.networkError(new IOException("GpPilot returned an invalid recommendation: "
								+ invalidReason)));
						return;
					}
					deliverRecommendation(callback, ApiResult.success(result));
				}
				catch (IOException | JsonParseException | DateTimeParseException e)
				{
					deliverRecommendation(callback, ApiResult.networkError(e));
				}
			}
		});
		return call;
	}

	private static String recommendationValidationError(RecommendationResponse response, int itemId, String action)
	{
		if (response == null)
		{
			return "empty response";
		}
		if (response.itemId == null)
		{
			return "missing item ID";
		}
		if (response.itemId != itemId)
		{
			return "item ID mismatch";
		}
		if (!action.equals(response.action))
		{
			return "action mismatch";
		}
		if (response.priceUpdatedAt == null)
		{
			return "missing price update time";
		}
		if (response.signal == null)
		{
			return "missing signal";
		}
		if (!Arrays.asList("favorable", "caution", "avoid", "hold").contains(response.signal))
		{
			return "unsupported signal";
		}
		if (response.recommendation == null)
		{
			return "missing recommendation";
		}
		String text = response.recommendation.trim();
		if (text.isEmpty())
		{
			return "empty recommendation";
		}
		if (text.length() > 240)
		{
			return "recommendation exceeds 240 characters";
		}
		try
		{
			Instant.parse(response.priceUpdatedAt);
		}
		catch (DateTimeParseException e)
		{
			return "invalid price update time";
		}
		return null;
	}

	private static void deliverRecommendation(Consumer<ApiResult<RecommendationResponse>> callback,
		ApiResult<RecommendationResponse> result)
	{
		try
		{
			callback.accept(result);
		}
		catch (RuntimeException e)
		{
			log.debug("GpPilot recommendation callback failed", e);
		}
	}

	private <T> void fetch(Tab tab, String endpoint, Map<String, ?> parameters, Type type,
		Consumer<ApiResult<T>> callback)
	{
		AtomicLong sequence = sequences.get(tab);
		long requestSequence = sequence.incrementAndGet();
		HttpUrl url = buildUrl(endpoint, parameters);
		String key = url.toString();
		CachedResponse cached;
		InFlight flight = null;
		boolean startCall = false;
		boolean freshCache;
		synchronized (this)
		{
			BatchRequest previousBatch = batchRequests.remove(tab);
			if (previousBatch != null) previousBatch.cancel();
			Subscription previous = subscriptions.remove(tab);
			InFlight reusableFlight = null;
			if (previous != null)
			{
				if (previous.key.equals(key))
				{
					previous.flight.subscribers.remove(previous.subscriber);
					reusableFlight = previous.flight;
				}
				else
				{
					detach(previous);
				}
			}
			cached = responseCache.get(key);
			freshCache = cached != null && cached.expiresAt > clock.getAsLong();
			if (!freshCache)
			{
				flight = reusableFlight != null && inFlight.get(key) == reusableFlight
					? reusableFlight : inFlight.get(key);
				if (flight == null)
				{
					Call call = client.newCall(new Request.Builder().url(url).get().build());
					flight = new InFlight(key, call, cacheTtlMillis(endpoint));
					inFlight.put(key, flight);
					startCall = true;
				}
				Subscriber<T> subscriber = new Subscriber<>(tab, requestSequence, type, callback, flight);
				flight.subscribers.add(subscriber);
				subscriptions.put(tab, new Subscription(key, subscriber, flight));
			}
		}
		if (freshCache)
		{
			notifyCached(tab, requestSequence, type, cached.json, false, callback);
			return;
		}
		if (cached != null)
		{
			notifyCached(tab, requestSequence, type, cached.json, true, callback);
		}
		if (startCall)
		{
			InFlight callFlight = flight;
			callFlight.call.enqueue(new Callback()
			{
				@Override
				public void onFailure(Call failedCall, IOException e)
				{
					finish(callFlight, ApiResult.networkError(e), null);
				}

				@Override
				public void onResponse(Call responseCall, Response response)
				{
					try (Response closeableResponse = response)
					{
						ResponseBody body = closeableResponse.body();
						String json = body == null ? "" : body.string();
						int code = closeableResponse.code();
						ApiResult<?> result;
						if (code == 400)
						{
							result = ApiResult.badRequest(parseDetails(json));
						}
						else if (code == 429)
						{
							result = ApiResult.rateLimited(parseRetryAfter(closeableResponse.header("Retry-After")));
						}
						else if (code == 502 || code >= 500)
						{
							result = ApiResult.unavailable();
						}
						else if (!closeableResponse.isSuccessful())
						{
							result = ApiResult.networkError(new IOException("GpPilot returned HTTP " + code));
						}
						else
						{
							finish(callFlight, ApiResult.success(null), json);
							return;
						}
						finish(callFlight, result, null);
					}
					catch (IOException e)
					{
						finish(callFlight, ApiResult.networkError(e), null);
					}
				}
			});
		}
	}

	public void cancel(Tab tab)
	{
		sequences.get(tab).incrementAndGet();
		synchronized (this)
		{
			BatchRequest batch = batchRequests.remove(tab);
			if (batch != null) batch.cancel();
			Subscription subscription = subscriptions.remove(tab);
			if (subscription != null)
			{
				detach(subscription);
			}
		}
	}

	private <T> CompletableFuture<ApiResult<PageResponse<T>>> fetchBatchPage(HttpUrl url, Type type,
		String endpoint, BatchRequest batch)
	{
		String key = url.toString();
		CachedResponse cached;
		synchronized (this)
		{
			cached = responseCache.get(key);
		}
		if (cached != null && cached.expiresAt > clock.getAsLong())
		{
			PageResponse<T> cachedPage = parseCachedPage(cached, type);
			if (cachedPage != null)
			{
				return CompletableFuture.completedFuture(ApiResult.cached(cachedPage, false));
			}
		}

		CompletableFuture<ApiResult<PageResponse<T>>> result = new CompletableFuture<>();
		Call call = client.newCall(new Request.Builder().url(url).get().build());
		batch.add(call);
		call.enqueue(new Callback()
		{
			@Override
			public void onFailure(Call failedCall, IOException error)
			{
				result.complete(ApiResult.networkError(error));
			}

			@Override
			public void onResponse(Call responseCall, Response response)
			{
				try (Response closeableResponse = response)
				{
					ResponseBody body = closeableResponse.body();
					String json = body == null ? "" : body.string();
					int code = closeableResponse.code();
					if (closeableResponse.isSuccessful())
					{
						try
						{
							PageResponse<T> page = gson.fromJson(json, type);
							if (page == null)
							{
								result.complete(ApiResult.networkError(new IOException("GpPilot returned an empty page")));
								return;
							}
							cacheResponse(key, json, cacheTtlMillis(endpoint));
							result.complete(ApiResult.success(page));
						}
						catch (JsonParseException error)
						{
							result.complete(ApiResult.networkError(error));
						}
						return;
					}

					ApiResult<PageResponse<T>> error;
					if (code == 400)
					{
						error = ApiResult.badRequest(parseDetails(json));
					}
					else if (code == 404)
					{
						error = ApiResult.notFound();
					}
					else if (code == 429)
					{
						error = ApiResult.rateLimited(parseRetryAfter(closeableResponse.header("Retry-After")));
					}
					else if (code == 502 || code >= 500)
					{
						error = ApiResult.unavailable();
					}
					else
					{
						error = ApiResult.networkError(new IOException("GpPilot returned HTTP " + code));
					}
					result.complete(error);
				}
				catch (IOException error)
				{
					result.complete(ApiResult.networkError(error));
				}
			}
		});
		return result;
	}

	private <T> PageResponse<T> parseCachedPage(CachedResponse cached, Type type)
	{
		if (cached == null) return null;
		try
		{
			return gson.fromJson(cached.json, type);
		}
		catch (JsonParseException error)
		{
			log.debug("Unable to parse cached GpPilot page", error);
			return null;
		}
	}

	private synchronized void cacheResponse(String key, String json, long ttlMillis)
	{
		responseCache.put(key, new CachedResponse(json, clock.getAsLong() + ttlMillis));
		while (responseCache.size() > MAX_CACHE_ENTRIES)
		{
			responseCache.remove(responseCache.keySet().iterator().next());
		}
	}

	private <T> void deliverBatch(Tab tab, long sequence, BatchRequest batch,
		Consumer<ApiResult<List<PageResponse<T>>>> callback, ApiResult<List<PageResponse<T>>> result)
	{
		synchronized (this)
		{
			if (batchRequests.get(tab) != batch) return;
			batchRequests.remove(tab);
		}
		if (sequences.get(tab).get() != sequence) return;
		try
		{
			callback.accept(result);
		}
		catch (RuntimeException error)
		{
			log.debug("GpPilot page batch callback failed", error);
		}
	}

	static long cacheTtlMillis(String endpoint)
	{
		return "alerts".equals(endpoint) ? ALERT_CACHE_TTL_MILLIS : CACHE_TTL_MILLIS;
	}

	public void cancelAll()
	{
		for (Tab tab : Tab.values())
		{
			cancel(tab);
		}
	}

	private void detach(Subscription subscription)
	{
		subscription.flight.subscribers.remove(subscription.subscriber);
		if (subscription.flight.subscribers.isEmpty()
			&& inFlight.remove(subscription.key, subscription.flight))
		{
			subscription.flight.call.cancel();
		}
	}

	private void finish(InFlight flight, ApiResult<?> result, String json)
	{
		List<Subscriber<?>> candidates;
		synchronized (this)
		{
			if (inFlight.get(flight.key) != flight) return;
			candidates = new ArrayList<>(flight.subscribers);
		}
		boolean validJson = json != null && isValidJson(json, candidates);
		List<Subscriber<?>> subscribers;
		synchronized (this)
		{
			if (inFlight.remove(flight.key, flight))
			{
				for (Subscriber<?> subscriber : flight.subscribers)
				{
					Subscription subscription = subscriptions.get(subscriber.tab);
					if (subscription != null && subscription.subscriber == subscriber)
					{
						subscriptions.remove(subscriber.tab);
					}
				}
				subscribers = new ArrayList<>(flight.subscribers);
				flight.subscribers.clear();
				if (validJson)
				{
					cacheResponse(flight.key, json, flight.cacheTtlMillis);
				}
			}
			else
			{
				return;
			}
		}
		for (Subscriber<?> subscriber : subscribers)
		{
			notifySubscriber(subscriber, result, json);
		}
	}

	synchronized int cacheSize()
	{
		return responseCache.size();
	}

	private <T> void notifyCached(Tab tab, long sequence, Type type, String json, boolean stale,
		Consumer<ApiResult<T>> callback)
	{
		if (sequences.get(tab).get() != sequence)
		{
			return;
		}
		try
		{
			T value = gson.fromJson(json, type);
			if (value != null && sequences.get(tab).get() == sequence)
			{
				callback.accept(ApiResult.cached(value, stale));
			}
		}
		catch (JsonParseException e)
		{
			log.debug("Unable to parse cached GpPilot response", e);
		}
	}

	private <T> boolean notifySubscriber(Subscriber<T> subscriber, ApiResult<?> result, String json)
	{
		if (sequences.get(subscriber.tab).get() != subscriber.sequence)
		{
			return false;
		}
		ApiResult<T> typedResult;
		boolean validJson = false;
		if (json != null)
		{
			try
			{
				T value = gson.fromJson(json, subscriber.type);
				if (value == null)
				{
					typedResult = ApiResult.networkError(new IOException("GpPilot returned an empty response"));
				}
				else
				{
					typedResult = ApiResult.success(value);
					validJson = true;
				}
			}
			catch (JsonParseException e)
			{
				log.debug("Unable to parse GpPilot response", e);
				typedResult = ApiResult.networkError(e);
			}
		}
		else
		{
			typedResult = cast(result);
		}
		try
		{
			subscriber.callback.accept(typedResult);
		}
		catch (RuntimeException e)
		{
			log.debug("GpPilot response callback failed", e);
		}
		return validJson;
	}

	private boolean isValidJson(String json, List<Subscriber<?>> subscribers)
	{
		for (Subscriber<?> subscriber : subscribers)
		{
			try
			{
				Object value = gson.fromJson(json, subscriber.type);
				if (value != null) return true;
			}
			catch (JsonParseException e)
			{
				log.debug("Unable to validate GpPilot response for caching", e);
			}
		}
		return false;
	}

	@SuppressWarnings("unchecked")
	private static <T> ApiResult<T> cast(ApiResult<?> result)
	{
		return (ApiResult<T>) result;
	}

	private static long parseRetryAfter(String value)
	{
		if (value == null || value.trim().isEmpty())
		{
			return 0;
		}
		try
		{
			long seconds = Long.parseLong(value.trim());
			return System.currentTimeMillis() + Math.max(0, seconds) * 1000L;
		}
		catch (NumberFormatException ignored)
		{
			SimpleDateFormat format = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
			format.setTimeZone(TimeZone.getTimeZone("GMT"));
			Date retryAt = format.parse(value, new ParsePosition(0));
			return retryAt == null ? 0 : Math.max(System.currentTimeMillis(), retryAt.getTime());
		}
	}

	private static final class RecommendationRequest
	{
		private final int itemId;
		private final String action;

		private RecommendationRequest(int itemId, String action)
		{
			this.itemId = itemId;
			this.action = action;
		}
	}

	private static final class BatchRequest
	{
		private final List<Call> calls = new ArrayList<>();
		private boolean cancelled;

		private synchronized void add(Call call)
		{
			if (cancelled)
			{
				call.cancel();
			}
			else
			{
				calls.add(call);
			}
		}

		private synchronized void cancel()
		{
			cancelled = true;
			for (Call call : calls)
			{
				call.cancel();
			}
			calls.clear();
		}
	}

	private static final class CachedResponse
	{
		private final String json;
		private final long expiresAt;

		private CachedResponse(String json, long expiresAt)
		{
			this.json = json;
			this.expiresAt = expiresAt;
		}
	}

	private static final class InFlight
	{
		private final String key;
		private final Call call;
		private final long cacheTtlMillis;
		private final List<Subscriber<?>> subscribers = new ArrayList<>();

		private InFlight(String key, Call call, long cacheTtlMillis)
		{
			this.key = key;
			this.call = call;
			this.cacheTtlMillis = cacheTtlMillis;
		}
	}

	private static final class Subscription
	{
		private final String key;
		private final Subscriber<?> subscriber;
		private final InFlight flight;

		private Subscription(String key, Subscriber<?> subscriber, InFlight flight)
		{
			this.key = key;
			this.subscriber = subscriber;
			this.flight = flight;
		}
	}

	private static final class Subscriber<T>
	{
		private final Tab tab;
		private final long sequence;
		private final Type type;
		private final Consumer<ApiResult<T>> callback;
		private final InFlight flight;

		private Subscriber(Tab tab, long sequence, Type type, Consumer<ApiResult<T>> callback, InFlight flight)
		{
			this.tab = tab;
			this.sequence = sequence;
			this.type = type;
			this.callback = callback;
			this.flight = flight;
		}
	}

	public static String resolveItemUrl(String itemPath)
	{
		if (itemPath == null || itemPath.trim().isEmpty())
		{
			return "https://gppilot.lovable.app";
		}
		HttpUrl root = HttpUrl.parse("https://gppilot.lovable.app");
		HttpUrl resolved = root.resolve(itemPath);
		return resolved == null || !"https".equals(resolved.scheme())
			|| !"gppilot.lovable.app".equals(resolved.host())
			? "https://gppilot.lovable.app" : resolved.toString();
	}

	private static String normalize(String endpoint, String key, String raw)
	{
		String value = raw.trim();
		if ("ids".equals(key) && "prices".equals(endpoint))
		{
			TreeSet<Integer> ids = new TreeSet<>();
			for (String token : value.split(","))
			{
				try
				{
					int id = Integer.parseInt(token.trim());
					if (id > 0) ids.add(id);
				}
				catch (NumberFormatException ignored)
				{
					// Invalid item IDs are deliberately omitted from the request.
				}
				if (ids.size() == 50) break;
			}
			if (ids.isEmpty()) return null;
			List<String> values = new ArrayList<>();
			for (Integer id : ids) values.add(id.toString());
			return String.join(",", values);
		}
		if ("q".equals(key))
		{
			return value.isEmpty() ? null : value.substring(0, Math.min(100, value.length()));
		}
		if ("types".equals(key))
		{
			return normalizeList(value, ENUMS.get("types"), false);
		}
		if ("include".equals(key) || "exclude".equals(key))
		{
			return normalizeList(value, null, true);
		}
		if ("category".equals(key))
		{
			Set<String> values = "alch".equals(endpoint) ? ENUMS.get("alchcategory") : ENUMS.get("category");
			return values.contains(value) ? value : null;
		}
		if ("sort".equals(key))
		{
			Set<String> values = "alch".equals(endpoint) ? ENUMS.get("alchsort")
				: "flips".equals(endpoint) ? ENUMS.get("flipsort") : ENUMS.get("fluxsort");
			return values.contains(value) ? value : null;
		}
		if (ENUMS.containsKey(key))
		{
			return ENUMS.get(key).contains(value) ? value : null;
		}
		if ("profitable".equals(key))
		{
			return "true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value) ? value.toLowerCase() : null;
		}
		if (isNumeric(key))
		{
			try
			{
				BigDecimal decimal = new BigDecimal(value);
				double number = decimal.doubleValue();
				if (!Double.isFinite(number) || number < 0 || (number == 0 && !"limit".equals(key)))
				{
					return null;
				}
				if (INTEGER_PARAMS.contains(key) && number != Math.rint(number))
				{
					return null;
				}
				if (("limit".equals(key) && (number < 1 || number > ("alerts".equals(endpoint) ? 25 : 100)))
					|| ("offset".equals(key) && number == 0))
				{
					return null;
				}
				return decimal.stripTrailingZeros().toPlainString();
			}
			catch (NumberFormatException e)
			{
				return null;
			}
		}
		return value.isEmpty() ? null : value;
	}

	private static boolean isNumeric(String key)
	{
		return key.startsWith("min") || key.startsWith("max") || Arrays.asList("cash", "limit", "offset").contains(key);
	}

	private static String normalizeList(String value, Set<String> allowed, boolean numeric)
	{
		if (value.isEmpty())
		{
			return null;
		}
		Set<String> unique = numeric ? new TreeSet<>() : new TreeSet<>();
		for (String token : value.split(","))
		{
			String part = token.trim();
			if (part.isEmpty())
			{
				continue;
			}
			if (numeric)
			{
				try
				{
					int id = Integer.parseInt(part);
					if (id > 0)
					{
						unique.add(Integer.toString(id));
					}
				}
				catch (NumberFormatException ignored)
				{
					// Invalid item IDs are deliberately omitted from the request.
				}
			}
			else if (allowed.contains(part))
			{
				unique.add(part);
			}
			if (unique.size() == 200)
			{
				break;
			}
		}
		return unique.isEmpty() ? null : String.join(",", unique);
	}

	private List<String> parseDetails(String json)
	{
		try
		{
			ApiErrorBody body = gson.fromJson(json, ApiErrorBody.class);
			if (body != null && body.details != null && !body.details.isEmpty())
			{
				List<String> details = new ArrayList<>();
				for (ApiErrorBody.Detail detail : body.details)
				{
					if (detail != null && detail.message != null && !detail.message.trim().isEmpty())
					{
						details.add(detail.path == null || detail.path.isEmpty()
							? detail.message : detail.path + ": " + detail.message);
					}
				}
				if (!details.isEmpty())
				{
					return details;
				}
			}
		}
		catch (JsonParseException e)
		{
			log.debug("Unable to parse GpPilot validation response", e);
		}
		return Collections.singletonList("The API rejected one or more filter values.");
	}

	private static Set<String> set(String... values)
	{
		return Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(values)));
	}
}
