package com.gppilot.ui;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.OkHttpClient;
import org.junit.Test;
import static org.junit.Assert.*;

public class ItemIconLoaderTest
{
	@Test
	public void doesNotRequestIconsFromOutsideGpPilotHost()
	{
		AtomicInteger requests = new AtomicInteger();
		OkHttpClient client = new OkHttpClient.Builder()
			.addInterceptor(chain -> {
				requests.incrementAndGet();
				throw new IOException("Unexpected external icon request");
			})
			.build();
		ItemIconLoader loader = new ItemIconLoader(client);

		loader.load(4151, "https://oldschool.runescape.wiki/images/example.png", ignored -> { });

		assertEquals(0, requests.get());
		loader.cancelAll();
	}
}
