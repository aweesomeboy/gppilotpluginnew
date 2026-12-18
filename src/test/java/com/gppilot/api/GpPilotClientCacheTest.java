package com.gppilot.api;

import com.gppilot.api.dto.FlipItem;
import com.gppilot.api.dto.PageResponse;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import okhttp3.OkHttpClient;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class GpPilotClientCacheTest
{
	private HttpServer server;
	private ExecutorService serverExecutor;
	private final AtomicInteger requestCount = new AtomicInteger();
	private volatile Handler handler;

	@Before
	public void startServer() throws IOException
	{
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		serverExecutor = Executors.newCachedThreadPool();
		server.setExecutor(serverExecutor);
		server.createContext("/api/public/", exchange -> {
			requestCount.incrementAndGet();
			handler.handle(exchange);
		});
		server.start();
		handler = exchange -> respond(exchange, 200, pageJson(1, "item"));
	}

	@After
	public void stopServer()
	{
		if (server != null) server.stop(0);
		if (serverExecutor != null) serverExecutor.shutdownNow();
	}

	@Test
	public void cachesByEndpointAndEntireNormalizedQuery()
	{
		GpPilotClient client = client(System::currentTimeMillis);
		Map<String, Object> first = params("category", "all", "limit", 25);
		Map<String, Object> reordered = params("limit", "025", "category", "all");

		CountDownLatch firstResponse = new CountDownLatch(1);
		client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", first, FlipItem.class, ignored -> firstResponse.countDown());
		await(firstResponse, 3);
		CountDownLatch secondResponse = new CountDownLatch(1);
		client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", params("category", "all", "limit", 25, "offset", 25),
			FlipItem.class, ignored -> secondResponse.countDown());
		await(secondResponse, 3);
		CountDownLatch cachedResponse = new CountDownLatch(1);
		client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", reordered, FlipItem.class, ignored -> cachedResponse.countDown());
		await(cachedResponse, 1);
		CountDownLatch endpointResponse = new CountDownLatch(1);
		client.fetchPage(GpPilotClient.Tab.ALCH, "alch", reordered, FlipItem.class, ignored -> endpointResponse.countDown());
		await(endpointResponse, 3);

		assertEquals("Pagination and endpoint must isolate entries; reordered identical params should share",
			3, requestCount.get());
	}

	@Test
	public void expiredEntryIsShownImmediatelyWhileRefreshRuns()
	{
		AtomicLong now = new AtomicLong(1_000L);
		GpPilotClient client = client(now::get);
		List<ApiResult<PageResponse<FlipItem>>> results = Collections.synchronizedList(new ArrayList<>());
		CountDownLatch initial = new CountDownLatch(1);
		client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", params("limit", 10), FlipItem.class, result -> {
			results.add(result);
			initial.countDown();
		});
		await(initial, 3);

		now.addAndGet(GpPilotClient.CACHE_TTL_MILLIS + 1);
		handler = exchange -> respond(exchange, 503, "{}");
		CountDownLatch staleAndFailure = new CountDownLatch(2);
		client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", params("limit", 10), FlipItem.class, result -> {
			results.add(result);
			staleAndFailure.countDown();
		});

		await(staleAndFailure, 5);
		assertEquals(3, results.size());
		assertTrue(results.get(1).isSuccess());
		assertTrue(results.get(1).isCached());
		assertTrue(results.get(1).isStaleCache());
		assertEquals("item", results.get(1).getValue().items.get(0).name);
		assertFalse(results.get(2).isSuccess());
		assertEquals(2, requestCount.get());
	}

	@Test
	public void alertCacheExpiresBeforeTenSecondManualAssistPoll()
	{
		AtomicLong now = new AtomicLong(1_000L);
		handler = exchange -> respond(exchange, 200, "{\"items\":[]}");
		GpPilotClient client = client(now::get);

		CountDownLatch first = new CountDownLatch(1);
		client.fetchAlerts(params("types", "flip"), result -> {
			assertTrue(result.isSuccess());
			first.countDown();
		});
		await(first, 3);

		now.addAndGet(GpPilotClient.ALERT_CACHE_TTL_MILLIS + 1);
		CountDownLatch second = new CountDownLatch(1);
		client.fetchAlerts(params("types", "flip"), result -> {
			if (!result.isCached())
			{
				assertTrue(result.isSuccess());
				second.countDown();
			}
		});
		await(second, 3);

		assertEquals(2, requestCount.get());
	}

	@Test
	public void boundsSuccessfulResponseCacheToFiftyEntries()
	{
		GpPilotClient client = client(System::currentTimeMillis);
		for (int i = 0; i < GpPilotClient.MAX_CACHE_ENTRIES + 1; i++)
		{
			CountDownLatch response = new CountDownLatch(1);
			client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", params("q", "item" + i),
				FlipItem.class, ignored -> response.countDown());
			await(response, 5);
		}
		assertEquals(GpPilotClient.MAX_CACHE_ENTRIES, client.cacheSize());
		CountDownLatch evicted = new CountDownLatch(1);
		client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", params("q", "item0"),
			FlipItem.class, ignored -> evicted.countDown());
		await(evicted, 5);
		assertEquals(GpPilotClient.MAX_CACHE_ENTRIES + 2, requestCount.get());
	}

	@Test
	public void deduplicatesIdenticalConcurrentRequestsAcrossTabs()
	{
		CountDownLatch requestStarted = new CountDownLatch(1);
		CountDownLatch allowResponse = new CountDownLatch(1);
		handler = exchange -> {
			requestStarted.countDown();
			await(allowResponse, 2);
			respond(exchange, 200, pageJson(1, "item"));
		};
		GpPilotClient client = client(System::currentTimeMillis);
		CountDownLatch callbacks = new CountDownLatch(2);
		Map<String, Object> query = params("limit", 10);
		client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", query, FlipItem.class, ignored -> callbacks.countDown());
		await(requestStarted, 5);
		client.fetchPage(GpPilotClient.Tab.ALCH, "flips", query, FlipItem.class, ignored -> callbacks.countDown());
		allowResponse.countDown();
		await(callbacks, 5);
		assertEquals(1, requestCount.get());
	}

	@Test
	public void fetchesAndCachesPageBatchVariants()
	{
		handler = exchange -> {
			String query = URI.create(exchange.getRequestURI().toString()).getQuery();
			if (query.contains("q=guam"))
			{
				respond(exchange, 200, pageJson(1, "Guam leaf"));
			}
			else
			{
				respond(exchange, 200, pageJson(2, "Ranarr weed"));
			}
		};
		GpPilotClient client = client(System::currentTimeMillis);
		List<Map<String, ?>> variants = new ArrayList<>();
		variants.add(params("q", "guam", "limit", 100));
		variants.add(params("q", "ranarr", "limit", 100));
		CountDownLatch response = new CountDownLatch(1);
		client.fetchPageBatch(GpPilotClient.Tab.FLIPS, "flips", variants, FlipItem.class, result -> {
			assertTrue(result.getError() == null);
			assertTrue(result.isSuccess());
			assertEquals(2, result.getValue().size());
			assertEquals("Guam leaf", result.getValue().get(0).items.get(0).name);
			assertEquals("Ranarr weed", result.getValue().get(1).items.get(0).name);
			response.countDown();
		});

		await(response, 5);
		assertEquals(2, requestCount.get());

		CountDownLatch cached = new CountDownLatch(1);
		client.fetchPageBatch(GpPilotClient.Tab.FLIPS, "flips", variants, FlipItem.class, result -> {
			assertTrue(result.isSuccess());
			assertTrue(result.isCached());
			cached.countDown();
		});
		await(cached, 1);
		assertEquals(2, requestCount.get());
	}

	@Test
	public void cancelsPageBatchWhenTabQueryChanges() throws IOException
	{
		CountDownLatch slowRequests = new CountDownLatch(2);
		CountDownLatch allowSlowResponses = new CountDownLatch(1);
		CountDownLatch slowResponsesFinished = new CountDownLatch(2);
		handler = exchange -> {
			String query = URI.create(exchange.getRequestURI().toString()).getQuery();
			if (query.contains("q=fast"))
			{
				respond(exchange, 200, pageJson(3, "fast"));
				return;
			}
			slowRequests.countDown();
			try
			{
				await(allowSlowResponses, 3);
				respond(exchange, 200, pageJson(1, "slow"));
			}
			finally
			{
				slowResponsesFinished.countDown();
			}
		};
		GpPilotClient client = client(System::currentTimeMillis);
		List<Map<String, ?>> variants = new ArrayList<>();
		variants.add(params("q", "guam", "limit", 100));
		variants.add(params("q", "ranarr", "limit", 100));
		AtomicBoolean batchDelivered = new AtomicBoolean();
		client.fetchPageBatch(GpPilotClient.Tab.FLIPS, "flips", variants, FlipItem.class,
			ignored -> batchDelivered.set(true));

		await(slowRequests, 5);
		CountDownLatch fastResponse = new CountDownLatch(1);
		client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", params("q", "fast"), FlipItem.class,
			result -> fastResponse.countDown());
		await(fastResponse, 5);
		allowSlowResponses.countDown();
		await(slowResponsesFinished, 5);

		assertFalse(batchDelivered.get());
	}

	@Test
	public void reportsBatchRateLimitInsteadOfReturningPartialPages()
	{
		handler = exchange -> {
			String query = URI.create(exchange.getRequestURI().toString()).getQuery();
			if (query.contains("q=ranarr"))
			{
				exchange.getResponseHeaders().add("Retry-After", "30");
				respond(exchange, 429, "{}");
			}
			else
			{
				respond(exchange, 200, pageJson(1, "Guam leaf"));
			}
		};
		GpPilotClient client = client(System::currentTimeMillis);
		List<Map<String, ?>> variants = new ArrayList<>();
		variants.add(params("q", "guam", "limit", 100));
		variants.add(params("q", "ranarr", "limit", 100));
		CountDownLatch response = new CountDownLatch(1);
		client.fetchPageBatch(GpPilotClient.Tab.FLIPS, "flips", variants, FlipItem.class, result -> {
			assertEquals(ApiResult.Kind.RATE_LIMITED, result.getKind());
			response.countDown();
		});

		await(response, 5);
	}

	@Test
	public void ignoresOutOfOrderReplyAfterQueryChanges()
	{
		CountDownLatch slowStarted = new CountDownLatch(1);
		CountDownLatch allowSlowResponse = new CountDownLatch(1);
		CountDownLatch slowFinished = new CountDownLatch(1);
		handler = exchange -> {
			String query = URI.create(exchange.getRequestURI().toString()).getQuery();
			if (query.contains("q=slow"))
			{
				slowStarted.countDown();
				try
				{
					await(allowSlowResponse, 2);
					respond(exchange, 200, pageJson(1, "slow"));
				}
				finally
				{
					slowFinished.countDown();
				}
			}
			else
			{
				respond(exchange, 200, pageJson(2, "fast"));
			}
		};
		GpPilotClient client = client(System::currentTimeMillis);
		List<String> delivered = Collections.synchronizedList(new ArrayList<>());
		CountDownLatch latest = new CountDownLatch(1);
		client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", params("q", "slow"), FlipItem.class,
			result -> delivered.add("slow"));
		await(slowStarted, 5);
		client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", params("q", "fast"), FlipItem.class, result -> {
			if (result.isSuccess()) delivered.add(result.getValue().items.get(0).name);
			latest.countDown();
		});
		await(latest, 5);
		allowSlowResponse.countDown();
		await(slowFinished, 5);
		assertEquals(Collections.singletonList("fast"), delivered);
	}

	@Test
	public void parsesRetryAfterForRateLimitResponse()
	{
		handler = exchange -> {
			exchange.getResponseHeaders().add("Retry-After", "30");
			respond(exchange, 429, "{}");
		};
		GpPilotClient client = client(System::currentTimeMillis);
		CountDownLatch response = new CountDownLatch(1);
		AtomicLong retryAt = new AtomicLong();
		long before = System.currentTimeMillis();
		client.fetchPage(GpPilotClient.Tab.FLIPS, "flips", params("limit", 10), FlipItem.class, result -> {
			assertEquals(ApiResult.Kind.RATE_LIMITED, result.getKind());
			retryAt.set(result.getRetryAfterMillis());
			response.countDown();
		});
		await(response, 5);
		assertTrue(retryAt.get() >= before + 29_000L);
	}

	private GpPilotClient client(java.util.function.LongSupplier clock)
	{
		OkHttpClient http = new OkHttpClient.Builder()
			.connectTimeout(2, TimeUnit.SECONDS)
			.readTimeout(2, TimeUnit.SECONDS)
			.callTimeout(4, TimeUnit.SECONDS)
			.build();
		String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/api/public";
		return new GpPilotClient(http, new Gson(), baseUrl, clock);
	}

	private static Map<String, Object> params(Object... pairs)
	{
		Map<String, Object> result = new LinkedHashMap<>();
		for (int i = 0; i < pairs.length; i += 2)
		{
			result.put((String) pairs[i], pairs[i + 1]);
		}
		return result;
	}

	private static String pageJson(int id, String name)
	{
		return "{\"items\":[{\"id\":" + id + ",\"name\":\"" + name
			+ "\"}],\"count\":1,\"total\":1,\"offset\":0}";
	}

	private static void respond(HttpExchange exchange, int code, String json) throws IOException
	{
		byte[] body = json.getBytes(StandardCharsets.UTF_8);
		try
		{
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(code, body.length);
			exchange.getResponseBody().write(body);
		}
		finally
		{
			exchange.close();
		}
	}

	private static void await(CountDownLatch latch, int seconds)
	{
		try
		{
			assertTrue("Timed out waiting for HTTP test event", latch.await(seconds, TimeUnit.SECONDS));
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			fail("Interrupted waiting for HTTP test event");
		}
	}

	@FunctionalInterface
	private interface Handler
	{
		void handle(HttpExchange exchange) throws IOException;
	}
}
