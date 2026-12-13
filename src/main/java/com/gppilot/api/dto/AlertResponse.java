package com.gppilot.api.dto;

import java.util.List;

public class AlertResponse
{
	public String source;
	public String generatedAt;
	public String priceUpdatedAt;
	public Integer total;
	public Integer count;
	public Integer limit;
	public Object filters;
	public List<AlertItem> items;
}
