package com.gppilot.api;

import com.gppilot.api.dto.AlertResponse;
import com.gppilot.api.dto.AlchItem;
import com.gppilot.api.dto.FlipItem;
import com.gppilot.api.dto.FluxItem;
import com.gppilot.api.dto.PageResponse;
import com.gppilot.api.dto.PriceResponse;
import com.gppilot.api.dto.TimeArbitrageResponse;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class GpPilotClientTest
{
	private final GpPilotClient client = new GpPilotClient(null, null);

	@Test
	public void omitsEmptyAndZeroFilters()
	{
		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("cash", 0);
		parameters.put("minPrice", 0);
		parameters.put("offset", 0);
		parameters.put("limit", 50);
		parameters.put("membership", "all");
		parameters.put("category", "high-volume");
		parameters.put("sort", "volumeSpike");
		parameters.put("q", "  ");
		String url = client.buildUrl("flips", parameters).toString();
		assertTrue(url.contains("category=high-volume"));
		assertTrue(url.contains("sort=volumeSpike"));
		assertTrue(url.contains("limit=50"));
		assertTrue(url.contains("membership=all"));
		assertFalse(url.contains("cash="));
		assertFalse(url.contains("minPrice="));
		assertFalse(url.contains("offset="));
		assertFalse(url.contains("q="));
	}

	@Test
	public void trimsSearchAndEncodesParameters()
	{
		StringBuilder query = new StringBuilder("  item&");
		for (int i = 0; i < 120; i++) query.append('x');
		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("q", query.toString());
		parameters.put("category", "all");
		String url = client.buildUrl("flips", parameters).toString();
		assertTrue(url.contains("q=item%26"));
		assertEquals(100, client.buildUrl("flips", parameters).queryParameter("q").length());
	}

	@Test
	public void joinsOnlyValidUniqueAlertIds()
	{
		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("include", "11, 12, 11, -1, nope");
		parameters.put("exclude", "20,21");
		String url = client.buildUrl("alerts", parameters).toString();
		assertEquals("11,12", client.buildUrl("alerts", parameters).queryParameter("include"));
		assertEquals("20,21", client.buildUrl("alerts", parameters).queryParameter("exclude"));
		assertFalse(url.contains("nope"));
	}

	@Test
	public void sortsAndDeduplicatesPriceIds()
	{
		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("ids", "536,4151,536,999999");
		String url = client.buildUrl("prices", parameters).toString();
		assertEquals("536,4151,999999", client.buildUrl("prices", parameters).queryParameter("ids"));
		assertTrue(url.contains("/api/public/prices?ids="));
	}

	@Test
	public void buildsPlanFeedUrlWithoutQueryParameters()
	{
		assertEquals("https://gppilot.lovable.app/api/public/time-arbitrage",
			client.buildUrl("time-arbitrage", Collections.emptyMap()).toString());
	}

	@Test
	public void cachesTheHourlyArbitrageFeedLongerThanLiveMarketData()
	{
		assertEquals(15 * 60_000L, GpPilotClient.cacheTtlMillis("time-arbitrage"));
		assertEquals(GpPilotClient.CACHE_TTL_MILLIS, GpPilotClient.cacheTtlMillis("flips"));
	}

	@Test
	public void omitsNonFiniteAndFractionalIntegerFilters()
	{
		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("minVolume", 1.5);
		parameters.put("maxRoi", Double.NaN);
		parameters.put("limit", 0);
		parameters.put("offset", 1.5);
		String url = client.buildUrl("flips", parameters).toString();
		assertFalse(url.contains("minVolume="));
		assertFalse(url.contains("maxRoi="));
		assertFalse(url.contains("limit="));
		assertFalse(url.contains("offset="));
	}

	@Test
	public void parsesOneSampleForEachEndpointAndPreservesNullMetrics() throws IOException
	{
		Gson gson = new Gson();
		PageResponse<FlipItem> flips = gson.fromJson(read("flips-sample.json"),
			TypeToken.getParameterized(PageResponse.class, FlipItem.class).getType());
		assertEquals(Long.valueOf(10_000), flips.items.get(0).netProfit);
		assertNull(flips.items.get(0).roiPercent);
		assertNull(flips.items.get(0).confidence);

		PageResponse<AlchItem> alch = gson.fromJson(read("alch-sample.json"),
			TypeToken.getParameterized(PageResponse.class, AlchItem.class).getType());
		assertNull(alch.items.get(0).profitPerAlch);
		assertEquals(Double.valueOf(148), alch.assumptions.natureRunePrice);

		PageResponse<FluxItem> flux = gson.fromJson(read("flux-sample.json"),
			TypeToken.getParameterized(PageResponse.class, FluxItem.class).getType());
		assertNull(flux.items.get(0).priceChangePercent);
		assertEquals("pump", flux.items.get(0).signal);

		AlertResponse alerts = gson.fromJson(read("alerts-sample.json"), AlertResponse.class);
		assertNull(alerts.items.get(0).roiPercent);
		assertEquals("flip-4151-1", alerts.items.get(0).alertKey);

		PriceResponse prices = gson.fromJson(read("prices-sample.json"), PriceResponse.class);
		assertEquals(Integer.valueOf(536), prices.items.get(0).id);
		assertEquals(Long.valueOf(2520), prices.items.get(0).instantBuyPrice);
		assertEquals(Long.valueOf(1767225540), prices.items.get(0).instantSellTime);
		assertEquals(Integer.valueOf(999999), prices.missingIds.get(0));
	}

	@Test
	public void parsesPublicArbitragePlansAndOptionalPrices()
	{
		String json = "{\"generatedAt\":\"2026-12-19T16:00:00Z\",\"priceUpdatedAt\":\"2026-12-19T15:00:00Z\","
			+ "\"stale\":false,\"total\":1,\"count\":1,\"items\":[{\"id\":4151,\"name\":\"Abyssal whip\","
			+ "\"avgNetGp\":1.07,\"expectedBuyGp\":1.07,\"expectedSellGp\":2.23,"
			+ "\"expectedNetGp\":0.16,\"expectedNetPct\":14.95,\"perLimit\":11.2,"
			+ "\"trades\":40,\"wins\":30,\"winPct\":75,\"confidenceScore\":88,"
			+ "\"qualityScore\":86,\"trainingCycles\":53,\"holdHours\":6,"
			+ "\"worstNetPct\":-8.5,\"averageLossPct\":-3.1,\"lostOver5Count\":2,"
			+ "\"lostOver5Pct\":5.0,\"last14\":[\"win\",\"loss\",\"none\"],"
			+ "\"buyLimit\":70,\"volume24h\":1000,\"buyHour\":20,\"sellHour\":21}]}";
		TimeArbitrageResponse response = new Gson().fromJson(json, TimeArbitrageResponse.class);

		assertEquals(Integer.valueOf(1), response.count);
		assertEquals(Integer.valueOf(4151), response.items.get(0).id);
		assertEquals(Double.valueOf(1.07), response.items.get(0).avgNetGp);
		assertEquals(Double.valueOf(1.07), response.items.get(0).expectedBuyGp);
		assertEquals(Double.valueOf(2.23), response.items.get(0).expectedSellGp);
		assertEquals(Double.valueOf(0.16), response.items.get(0).expectedNetGp);
		assertEquals(Double.valueOf(11.2), response.items.get(0).perLimit);
		assertEquals(Double.valueOf(14.95), response.items.get(0).expectedNetPct);
		assertEquals(Double.valueOf(75), response.items.get(0).winPct);
		assertEquals(Integer.valueOf(88), response.items.get(0).confidenceScore);
		assertEquals(Integer.valueOf(86), response.items.get(0).qualityScore);
		assertEquals(Integer.valueOf(53), response.items.get(0).trainingCycles);
		assertEquals(Integer.valueOf(6), response.items.get(0).holdHours);
		assertEquals(Double.valueOf(-8.5), response.items.get(0).worstNetPct);
		assertEquals(Double.valueOf(-3.1), response.items.get(0).averageLossPct);
		assertEquals(Integer.valueOf(2), response.items.get(0).lostOver5Count);
		assertEquals("loss", response.items.get(0).last14.get(1));
		assertEquals(Integer.valueOf(20), response.items.get(0).buyHour);
	}

	private static String read(String name) throws IOException
	{
		try (InputStream in = GpPilotClientTest.class.getResourceAsStream("/" + name))
		{
			assertNotNull(in);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
