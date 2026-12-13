package com.gppilot.api.dto;

import java.util.List;

public class PageResponse<T>
{
	public String source;
	public String priceUpdatedAt;
	public Integer total;
	public Integer count;
	public Integer offset;
	public Integer limit;
	public Object filters;
	public List<T> items;
	public Assumptions assumptions;

	public static class Assumptions
	{
		public Double natureRunePrice;
		public Double castsPerHour;
	}
}
