package com.gppilot.api;

import com.gppilot.api.dto.AlertResponse;
import com.gppilot.api.dto.ApiErrorBody;
import com.gppilot.api.dto.PageResponse;
import com.gppilot.api.dto.PriceResponse;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public final class GpPilotClient
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GpPilotClient.class);
	public static final String BASE_URL = "https://gppilot.lovable.app/api/public";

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
	private final ConcurrentHashMap<Tab, Call> activeCalls = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Tab, AtomicLong> sequences = new ConcurrentHashMap<>();

	public GpPilotClient(OkHttpClient client, Gson gson)
	{
		this.client = client;
		this.gson = gson;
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
		HttpUrl base = HttpUrl.parse(BASE_URL);
		HttpUrl.Builder builder = base.newBuilder().addPathSegment(endpoint);
		for (Map.Entry<String, ?> entry : parameters.entrySet())
		{
			String key = entry.getKey();
			if (!allowed.contains(key) || entry.getValue() == null)
			{
				continue;
			}
			String value = normalize(endpoint, key, String.valueOf(entry.getValue()));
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

	private <T> void fetch(Tab tab, String endpoint, Map<String, ?> parameters, Type type,
		Consumer<ApiResult<T>> callback)
	{
		AtomicLong sequence = sequences.get(tab);
		long requestSequence = sequence.incrementAndGet();
		Call previous = activeCalls.remove(tab);
		if (previous != null)
		{
			previous.cancel();
		}

		Request request = new Request.Builder().url(buildUrl(endpoint, parameters)).get().build();
		Call call = client.newCall(request);
		activeCalls.put(tab, call);
		call.enqueue(new Callback()
		{
			@Override
			public void onFailure(Call failedCall, IOException e)
			{
				activeCalls.remove(tab, failedCall);
				if (!failedCall.isCanceled() && sequence.get() == requestSequence)
				{
					callback.accept(ApiResult.networkError(e));
				}
			}

			@Override
			public void onResponse(Call responseCall, Response response)
			{
				ApiResult<T> result;
				try (Response closeableResponse = response)
				{
					ResponseBody body = closeableResponse.body();
					String json = body == null ? "" : body.string();
					if (closeableResponse.code() == 400)
					{
						result = ApiResult.badRequest(parseDetails(json));
					}
					else if (closeableResponse.code() == 502 || closeableResponse.code() >= 500)
					{
						result = ApiResult.unavailable();
					}
					else if (!closeableResponse.isSuccessful())
					{
						result = ApiResult.networkError(new IOException("GpPilot returned HTTP " + closeableResponse.code()));
					}
					else
					{
						result = ApiResult.success(gson.fromJson(json, type));
					}
				}
				catch (IOException | JsonParseException e)
				{
					log.debug("Unable to parse GpPilot response", e);
					result = ApiResult.networkError(e);
				}
				activeCalls.remove(tab, responseCall);
				if (!responseCall.isCanceled() && sequence.get() == requestSequence)
				{
					callback.accept(result);
				}
			}
		});
	}

	public void cancel(Tab tab)
	{
		sequences.get(tab).incrementAndGet();
		Call call = activeCalls.remove(tab);
		if (call != null)
		{
			call.cancel();
		}
	}

	public void cancelAll()
	{
		for (Tab tab : Tab.values())
		{
			cancel(tab);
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
				double number = Double.parseDouble(value);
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
				return value;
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
		LinkedHashSet<String> unique = new LinkedHashSet<>();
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
					if (Integer.parseInt(part) > 0)
					{
						unique.add(part);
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
