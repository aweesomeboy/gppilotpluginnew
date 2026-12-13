package com.gppilot.slots;

import com.gppilot.api.dto.PriceItem;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import net.runelite.client.config.ConfigManager;

public final class SlotReferenceStore
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SlotReferenceStore.class);
	private final ConfigManager configManager;
	private final Gson gson;

	public SlotReferenceStore(ConfigManager configManager, Gson gson)
	{
		this.configManager = configManager;
		this.gson = gson;
	}

	public synchronized Reference ensure(SlotSnapshot offer, PriceItem price)
	{
		Reference reference = read(offer.slot);
		boolean changed = false;
		if (reference == null || reference.itemId != offer.itemId || reference.price != offer.price
			|| reference.isBuy != offer.isBuy)
		{
			reference = new Reference();
			reference.itemId = offer.itemId;
			reference.price = offer.price;
			reference.isBuy = offer.isBuy;
			reference.referenceTime = offer.lastChangedMillis;
			changed = true;
		}
		if (reference.referencePrice == null && price != null)
		{
			reference.referencePrice = offer.isBuy ? price.instantSellPrice : price.instantBuyPrice;
			changed = reference.referencePrice != null;
		}
		if (changed) write(offer.slot, reference);
		return reference;
	}

	public synchronized Reference get(int slot)
	{
		return read(slot);
	}

	public synchronized void clear(int slot)
	{
		configManager.unsetRSProfileConfiguration("gppilot", key(slot));
	}

	private Reference read(int slot)
	{
		String json = configManager.getRSProfileConfiguration("gppilot", key(slot));
		if (json == null || json.trim().isEmpty()) return null;
		try
		{
			return gson.fromJson(json, Reference.class);
		}
		catch (JsonParseException e)
		{
			log.warn("Invalid saved GE slot reference for slot {}; clearing it", slot, e);
			configManager.unsetRSProfileConfiguration("gppilot", key(slot));
			return null;
		}
	}

	private void write(int slot, Reference reference)
	{
		configManager.setRSProfileConfiguration("gppilot", key(slot), gson.toJson(reference));
	}

	private static String key(int slot)
	{
		return "slotRef." + slot;
	}

	public static final class Reference
	{
		public int itemId;
		public long price;
		public boolean isBuy;
		public Long referencePrice;
		public long referenceTime;
	}
}
