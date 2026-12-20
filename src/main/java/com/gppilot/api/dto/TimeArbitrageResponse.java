package com.gppilot.api.dto;

import java.util.List;

public class TimeArbitrageResponse
{
	public String source;
	public String generatedAt;
	public String priceUpdatedAt;
	public Boolean stale;
	public Integer total;
	public Integer count;
	public Totals totals;
	public List<Opportunity> items;

	public static class Totals
	{
		public Integer trades;
		public Integer wins;
		public Double winPct;
		public Double avgNetPct;
		public Integer lostOver5Count;
		public Double lostOver5Pct;
	}

	public static class Opportunity
	{
		public Integer id;
		public String name;
		public String icon;
		public Boolean members;
		public Long buyLimit;
		public Long volume24h;
		public Integer trades;
		public Integer wins;
		public Double winPct;
		public Double avgNetPct;
		public Double avgNetGp;
		public Double worstNetPct;
		public Integer lostOver5Count;
		public Double lostOver5Pct;
		public Double averageLossPct;
		public Integer confidenceScore;
		public Integer trainingCycles;
		public Integer holdHours;
		public Integer qualityScore;
		public Integer buyHour;
		public Integer sellHour;
		public Double expectedBuyGp;
		public Double expectedSellGp;
		public Double expectedNetGp;
		public Double expectedNetPct;
		public Double perLimit;
		public List<String> last14;
		public List<Double> hourProfile;
	}
}
