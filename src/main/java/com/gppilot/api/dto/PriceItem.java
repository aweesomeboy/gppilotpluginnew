package com.gppilot.api.dto;

public class PriceItem
{
	public Integer id;
	public String name;
	public Boolean members;
	public Long buyLimit4h;
	public Long instantBuyPrice;
	public Long instantBuyTime;
	public Long instantSellPrice;
	public Long instantSellTime;
	public Long averageBuyPrice5m;
	public Long averageSellPrice5m;
	public Long volume5m;
	public Long averageBuyPrice24h;
	public Long averageSellPrice24h;
	public Long volume24h;
	public Long margin;
	public Long geTax;
	public Long netProfit;
	public String itemPath;
}
