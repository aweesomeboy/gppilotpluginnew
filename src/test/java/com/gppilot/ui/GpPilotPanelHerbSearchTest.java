package com.gppilot.ui;

import com.gppilot.api.ApiResult;
import com.gppilot.api.dto.FlipItem;
import com.gppilot.api.dto.PageResponse;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class GpPilotPanelHerbSearchTest
{
	@Test
	public void buildsApiQueriesForHerbNames()
	{
		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("q", "grimy");
		parameters.put("limit", 50);
		parameters.put("offset", 50);
		parameters.put("sort", "volume");

		List<Map<String, ?>> variants = GpPilotPanel.herbQueryVariants(parameters);

		assertEquals(15, variants.size());
		assertEquals("guam", variants.get(0).get("q"));
		assertEquals("toadflax", variants.get(5).get("q"));
		assertEquals("huasca", variants.get(14).get("q"));
		for (Map<String, ?> variant : variants)
		{
			assertEquals(100, variant.get("limit"));
			assertEquals("volume", variant.get("sort"));
			assertEquals(null, variant.get("offset"));
		}
	}

	@Test
	public void mergesCleanAndGrimyHerbsAndKeepsVolumeSort()
	{
		FlipItem cleanGuam = item(249, "Guam leaf", 1_000L);
		FlipItem grimyGuam = item(199, "Grimy guam leaf", 2_000L);
		FlipItem ranarr = item(257, "Ranarr weed", 1_500L);
		FlipItem seed = item(5291, "Guam seed", 4_000L);
		FlipItem potion = item(91, "Guam potion (unf)", 3_000L);

		PageResponse<FlipItem> first = page(cleanGuam, seed, grimyGuam);
		PageResponse<FlipItem> second = page(ranarr, potion, cleanGuam);
		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("sort", "volume");
		parameters.put("direction", "desc");

		ApiResult<PageResponse<FlipItem>> result = GpPilotPanel.mergeHerbPages(
			ApiResult.success(Arrays.asList(first, second)), parameters, 0);

		assertTrue(result.isSuccess());
		assertEquals(Arrays.asList("Grimy guam leaf", "Ranarr weed", "Guam leaf"),
			names(result.getValue().items));
		assertEquals(Integer.valueOf(3), result.getValue().total);

		parameters.put("direction", "asc");
		ApiResult<PageResponse<FlipItem>> ascending = GpPilotPanel.mergeHerbPages(
			ApiResult.success(Arrays.asList(first, second)), parameters, 0);
		assertEquals(Arrays.asList("Guam leaf", "Ranarr weed", "Grimy guam leaf"),
			names(ascending.getValue().items));
	}

	private static FlipItem item(int id, String name, long volume)
	{
		FlipItem item = new FlipItem();
		item.id = id;
		item.name = name;
		item.volume24h = volume;
		return item;
	}

	private static PageResponse<FlipItem> page(FlipItem... items)
	{
		PageResponse<FlipItem> page = new PageResponse<>();
		page.items = Arrays.asList(items);
		return page;
	}

	private static List<String> names(List<FlipItem> items)
	{
		List<String> names = new ArrayList<>();
		for (FlipItem item : items) names.add(item.name);
		return names;
	}
}
