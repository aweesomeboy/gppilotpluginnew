package com.gppilot.ui;

import com.gppilot.api.ApiResult;
import com.gppilot.api.dto.RecommendationResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class GeRecommendationServiceTest
{
	@Test
	public void loadsOnceForSelectedItemAndCachesTheSuccessfulResult()
	{
		FakeRequester requester = new FakeRequester();
		GeRecommendationService service = new GeRecommendationService(requester, () -> 1000L);

		assertEquals(GeRecommendationService.Status.LOADING,
			service.select(true, 4151, "BUY").status);
		assertEquals(GeRecommendationService.Status.LOADING,
			service.select(true, 4151, "BUY").status);
		assertEquals(1, requester.requests.size());

		requester.requests.get(0).reply(ApiResult.success(response(4151, "buy", "favorable",
			"Market looks stable")));
		assertEquals(GeRecommendationService.Status.READY, service.getSnapshot().status);
		assertEquals(GeRecommendationService.Status.READY, service.select(true, 4151, "BUY").status);
		assertEquals(1, requester.requests.size());
	}

	@Test
	public void cancelsPreviousRequestAndIgnoresItsLateResponse()
	{
		FakeRequester requester = new FakeRequester();
		GeRecommendationService service = new GeRecommendationService(requester, () -> 1000L);

		service.select(true, 4151, "BUY");
		service.select(true, 536, "SELL");
		assertTrue(requester.requests.get(0).cancelled.get());
		assertEquals(GeRecommendationService.Status.LOADING, service.getSnapshot().status);
		assertEquals("SELL", service.getSnapshot().side);

		requester.requests.get(0).reply(ApiResult.success(response(4151, "buy", "favorable", "Old result")));
		assertEquals(GeRecommendationService.Status.LOADING, service.getSnapshot().status);

		requester.requests.get(1).reply(ApiResult.success(response(536, "sell", "caution", "New result")));
		assertEquals(GeRecommendationService.Status.READY, service.getSnapshot().status);
		assertEquals(Integer.valueOf(536), service.getSnapshot().response.itemId);
	}

	@Test
	public void clearsAndCancelsWhenSelectionIsNoLongerEligible()
	{
		FakeRequester requester = new FakeRequester();
		GeRecommendationService service = new GeRecommendationService(requester, () -> 1000L);

		service.select(true, 4151, "BUY");
		assertEquals(GeRecommendationService.Status.IDLE, service.select(false, 4151, "BUY").status);
		assertTrue(requester.requests.get(0).cancelled.get());
		requester.requests.get(0).reply(ApiResult.success(response(4151, "buy", "favorable", "Late result")));
		assertEquals(GeRecommendationService.Status.IDLE, service.getSnapshot().status);
		assertEquals(GeRecommendationService.Status.IDLE, service.select(true, 0, "BUY").status);
	}

	@Test
	public void backsOffAfterAnUnavailableResponseInsteadOfRetryingEveryRender()
	{
		FakeRequester requester = new FakeRequester();
		AtomicLong now = new AtomicLong(1000L);
		GeRecommendationService service = new GeRecommendationService(requester, now::get);

		service.select(true, 4151, "BUY");
		requester.requests.get(0).reply(ApiResult.networkError(new IOException("offline")));
		assertEquals(GeRecommendationService.Status.UNAVAILABLE, service.getSnapshot().status);
		assertEquals(GeRecommendationService.Status.UNAVAILABLE, service.select(true, 4151, "BUY").status);
		assertEquals(1, requester.requests.size());

		now.addAndGet(15_001L);
		assertEquals(GeRecommendationService.Status.LOADING, service.select(true, 4151, "BUY").status);
		assertEquals(2, requester.requests.size());
	}

	@Test
	public void rejectsMismatchedSelectionAndKeepsFullRecommendationForWrapping()
	{
		FakeRequester requester = new FakeRequester();
		GeRecommendationService service = new GeRecommendationService(requester, () -> 1000L);
		service.select(true, 4151, "BUY");
		requester.requests.get(0).reply(ApiResult.success(response(536, "buy", "favorable", "Wrong item")));
		assertEquals(GeRecommendationService.Status.UNAVAILABLE, service.getSnapshot().status);

		FakeRequester goodRequester = new FakeRequester();
		GeRecommendationService goodService = new GeRecommendationService(goodRequester, () -> 1000L);
		goodService.select(true, 4151, "BUY");
		goodRequester.requests.get(0).reply(ApiResult.success(response(4151, "buy", "favorable",
			"Stable\tmarket\nand healthy volume with a much longer explanation that should remain fully readable "
				+ "inside the Grand Exchange information box after word wrapping")));
		List<GeSlotInfoFormatter.Row> rows = GeSlotInfoFormatter.recommendationRows(
			goodService.getSnapshot(), new GpPilotTheme());

		assertEquals(2, rows.size());
		assertEquals("AI BUY · info", rows.get(0).label);
		assertEquals("Favorable", rows.get(0).value);
		assertEquals("Stable market and healthy volume with a much longer explanation that should remain fully readable "
			+ "inside the Grand Exchange information box after word wrapping", rows.get(1).label);
		assertEquals("", rows.get(1).value);
		assertTrue(rows.get(1).fullWidth);
	}

	private static RecommendationResponse response(int itemId, String action, String signal, String text)
	{
		RecommendationResponse response = new RecommendationResponse();
		response.itemId = itemId;
		response.action = action;
		response.priceUpdatedAt = "2026-12-14T20:00:00Z";
		response.signal = signal;
		response.recommendation = text;
		return response;
	}

	private static final class FakeRequester implements GeRecommendationService.Requester
	{
		private final List<PendingRequest> requests = new ArrayList<>();

		@Override
		public GeRecommendationService.Cancelable fetch(int itemId, String action,
			Consumer<ApiResult<RecommendationResponse>> callback)
		{
			PendingRequest request = new PendingRequest(callback);
			requests.add(request);
			return () -> request.cancelled.set(true);
		}
	}

	private static final class PendingRequest
	{
		private final Consumer<ApiResult<RecommendationResponse>> callback;
		private final AtomicBoolean cancelled = new AtomicBoolean();

		private PendingRequest(Consumer<ApiResult<RecommendationResponse>> callback)
		{
			this.callback = callback;
		}

		private void reply(ApiResult<RecommendationResponse> result)
		{
			callback.accept(result);
		}
	}
}
