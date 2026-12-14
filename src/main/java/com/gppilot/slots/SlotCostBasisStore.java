package com.gppilot.slots;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import net.runelite.client.config.ConfigManager;

public final class SlotCostBasisStore
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SlotCostBasisStore.class);
	private static final String CONFIG_GROUP = "gppilot";
	private static final String CONFIG_KEY = "slotCostBasis";

	private final ConfigManager configManager;
	private final Gson gson;
	private SlotCostBasisLedger ledger;

	public SlotCostBasisStore(ConfigManager configManager, Gson gson)
	{
		this.configManager = configManager;
		this.gson = gson;
	}

	public synchronized SlotCostBasisLedger.CostBasis get(int itemId)
	{
		return ledger().get(itemId);
	}

	public synchronized void observe(SlotSnapshot offer, boolean loginSnapshot)
	{
		if (ledger().observe(offer, loginSnapshot))
		{
			save();
		}
	}

	public synchronized void clearOffer(int slot)
	{
		if (ledger().clearOffer(slot))
		{
			save();
		}
	}

	private SlotCostBasisLedger ledger()
	{
		if (ledger != null)
		{
			return ledger;
		}

		String json = configManager.getRSProfileConfiguration(CONFIG_GROUP, CONFIG_KEY);
		if (json == null || json.trim().isEmpty())
		{
			ledger = new SlotCostBasisLedger();
			return ledger;
		}

		try
		{
			ledger = new SlotCostBasisLedger(gson.fromJson(json, SlotCostBasisLedger.State.class));
		}
		catch (JsonParseException e)
		{
			log.warn("Invalid saved GE cost basis; clearing it", e);
			configManager.unsetRSProfileConfiguration(CONFIG_GROUP, CONFIG_KEY);
			ledger = new SlotCostBasisLedger();
		}
		return ledger;
	}

	private void save()
	{
		if (ledger.isEmpty())
		{
			configManager.unsetRSProfileConfiguration(CONFIG_GROUP, CONFIG_KEY);
		}
		else
		{
			configManager.setRSProfileConfiguration(CONFIG_GROUP, CONFIG_KEY, gson.toJson(ledger.snapshot()));
		}
	}
}
