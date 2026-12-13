package com.gppilot.api.dto;

public class FluxItem
{
	public Integer id;
	public String name;
	public String slug;
	public String itemPath;
	public String iconUrl;
	public Boolean members;
	public Long instantBuyPrice;
	public Long instantSellPrice;
	public String signal;
	public Double priceChangePercent;
	public Double volumeSpike;
	public Long volume5m;
	public Long averageBuyPrice5m;
	public Long averageSellPrice5m;
	public Long averageBuyPrice24h;
	public Long averageSellPrice24h;
	public Long volume24h;
	public Integer confidence;
	public Double momentumPercent;
	public Long buyLimit4h;
	public Long lastTrade;
}
