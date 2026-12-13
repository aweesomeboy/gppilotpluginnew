package com.gppilot.api.dto;

import java.util.List;

public class PriceResponse
{
	public String source;
	public String generatedAt;
	public String priceUpdatedAt;
	public Integer count;
	public List<PriceItem> items;
	public List<Integer> missingIds;
}
