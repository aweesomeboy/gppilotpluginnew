package com.gppilot.api;

import com.gppilot.api.dto.RecommendationResponse;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.OkHttpClient;
import okhttp3.Call;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class GpPilotRecommendationClientTest
{
	private final Gson gson = new Gson();
	private final AtomicInteger responseCode = new AtomicInteger(200);
	private final AtomicInteger requestCount = new AtomicInteger();
	private HttpServer server;
	private volatile String requestMethod;
	private volatile String requestPath;
	private volatile String requestBody;
	private volatile String responseJson;
	private GpPilotClient client;

	@Before
	public void startServer() throws IOException
	{
		responseJson = responseJson(4151, "buy", "favorable", "Market looks stable");
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/api/public/recommendation", exchange -> {
			requestCount.incrementAndGet();
			requestMethod = exchange.getRequestMethod();
			requestPath = exchange.getRequestURI().getPath();
			requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			respond(exchange, responseCode.get(), responseJson);
		});
		server.start();
		String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/api/public";
		client = new GpPilotClient(new OkHttpClient.Builder()
			.callTimeout(5, TimeUnit.SECONDS)
			.build(), gson, baseUrl);
	}

	@After
	public void stopServer()
	{
		if (server != null)
		{
			server.stop(0);
		}
	}

	@Test
	public void postsOnlyItemAndActionAndParsesMatchingRecommendation() throws Exception
	{
		Thread callerThread = Thread.currentThread();
		AtomicReference<ApiResult<RecommendationResponse>> result = new AtomicReference<>();
		AtomicReference<Thread> callbackThread = new AtomicReference<>();
		CountDownLatch completed = new CountDownLatch(1);

		Call call = client.fetchRecommendation(4151, "BUY", value -> {
			result.set(value);
			callbackThread.set(Thread.currentThread());
			completed.countDown();
		});

		assertNotNull(call);
		assertTrue(completed.await(5, TimeUnit.SECONDS));
		assertTrue(result.get().isSuccess());
		assertEquals(Integer.valueOf(4151), result.get().getValue().itemId);
		assertEquals("buy", result.get().getValue().action);
		assertEquals("POST", requestMethod);
		assertEquals("/api/public/recommendation", requestPath);
		JsonObject request = gson.fromJson(requestBody, JsonObject.class);
		assertEquals(2, request.size());
		assertEquals(4151, request.get("itemId").getAsInt());
		assertEquals("buy", request.get("action").getAsString());
		assertFalse("Network callback must not run on the calling thread", callbackThread.get() == callerThread);
	}

	@Test
	public void rejectsInvalidInputsBeforeSendingRequest()
	{
		assertInvalidRequest(0, "buy");
		assertInvalidRequest(4151, "hold");
		assertEquals(0, requestCount.get());
	}

	@Test
	public void rejectsResponseForDifferentItem()
	{
		responseJson = responseJson(536, "buy", "favorable", "Wrong item");
		ApiResult<RecommendationResponse> result = fetchAndWait();

		assertFalse(result.isSuccess());
		assertEquals(ApiResult.Kind.NETWORK_ERROR, result.getKind());
	}

	@Test
	public void classifiesUnknownItemsSeparatelyFromServerFailures()
	{
		responseCode.set(404);
		ApiResult<RecommendationResponse> result = fetchAndWait();

		assertEquals(ApiResult.Kind.NOT_FOUND, result.getKind());
	}

	@Test
	public void rejectsUnknownSignalAndMalformedTimestamp()
	{
		responseJson = responseJson(4151, "buy", "guaranteed", "Guaranteed profit");
		ApiResult<RecommendationResponse> unknownSignal = fetchAndWait();
		assertEquals(ApiResult.Kind.NETWORK_ERROR, unknownSignal.getKind());

		responseJson = responseJson.replace("2026-12-14T20:00:00Z", "not-a-time");
		ApiResult<RecommendationResponse> invalidTimestamp = fetchAndWait();
		assertEquals(ApiResult.Kind.NETWORK_ERROR, invalidTimestamp.getKind());
	}

	@Test
	public void enforcesTheContractRecommendationLengthLimit()
	{
		responseJson = responseJson(4151, "buy", "favorable", "a".repeat(240));
		ApiResult<RecommendationResponse> atLimit = fetchAndWait();
		assertTrue(atLimit.isSuccess());

		responseJson = responseJson(4151, "buy", "favorable", "a".repeat(241));
		ApiResult<RecommendationResponse> overLimit = fetchAndWait();
		assertEquals(ApiResult.Kind.NETWORK_ERROR, overLimit.getKind());
		assertTrue(overLimit.getError().getMessage().contains("240 characters"));
	}

	@Test
	public void handlesRateLimitWithoutExposingResponseBody()
	{
		responseCode.set(429);
		ApiResult<RecommendationResponse> result = fetchAndWait();

		assertEquals(ApiResult.Kind.RATE_LIMITED, result.getKind());
	}

	private ApiResult<RecommendationResponse> fetchAndWait()
	{
		AtomicReference<ApiResult<RecommendationResponse>> result = new AtomicReference<>();
		CountDownLatch completed = new CountDownLatch(1);
		client.fetchRecommendation(4151, "buy", value -> {
			result.set(value);
			completed.countDown();
		});
		try
		{
			assertTrue(completed.await(5, TimeUnit.SECONDS));
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new AssertionError("Interrupted waiting for recommendation response", e);
		}
		return result.get();
	}

	private void assertInvalidRequest(int itemId, String action)
	{
		try
		{
			client.fetchRecommendation(itemId, action, ignored -> { });
		}
		catch (IllegalArgumentException expected)
		{
			return;
		}
		throw new AssertionError("Expected invalid recommendation request to be rejected");
	}

	private static String responseJson(int itemId, String action, String signal, String recommendation)
	{
		return "{\"itemId\":" + itemId + ",\"action\":\"" + action
			+ "\",\"priceUpdatedAt\":\"2026-12-14T20:00:00Z\",\"signal\":\"" + signal
			+ "\",\"recommendation\":\"" + recommendation + "\"}";
	}

	private static void respond(HttpExchange exchange, int code, String json) throws IOException
	{
		byte[] body = json.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "application/json");
		exchange.sendResponseHeaders(code, body.length);
		try
		{
			exchange.getResponseBody().write(body);
		}
		finally
		{
			exchange.close();
		}
	}
}
