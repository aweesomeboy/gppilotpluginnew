package com.gppilot.ui;

import com.gppilot.api.GpPilotClient;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.swing.SwingUtilities;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public final class ItemIconLoader
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ItemIconLoader.class);
	private static final HttpUrl API_BASE = HttpUrl.parse(GpPilotClient.BASE_URL);
	private static final int MAX_CACHE_ENTRIES = 200;
	private static final int MAX_IMAGE_BYTES = 2 * 1024 * 1024;
	private static final int MAX_DIMENSION = 512;
	private static final long FAILURE_CACHE_MILLIS = 60_000L;

	private final OkHttpClient client;
	private final LinkedHashMap<String, CachedIcon> cache = new LinkedHashMap<>(16, .75f, true);
	private final Map<String, PendingIcon> pending = new LinkedHashMap<>();
	private boolean stopped;

	public ItemIconLoader(OkHttpClient client)
	{
		this.client = client;
	}

	void load(int itemId, String url, java.util.function.Consumer<BufferedImage> callback)
	{
		HttpUrl parsed = url == null ? null : HttpUrl.parse(url);
		if (itemId <= 0 || parsed == null || !"https".equals(parsed.scheme())
			|| API_BASE == null || !API_BASE.host().equals(parsed.host()))
		{
			return;
		}
		String key = itemId + ":" + parsed;
		CachedIcon cached;
		PendingIcon request;
		synchronized (this)
		{
			if (stopped) return;
			cached = cache.get(key);
			if (cached != null && (cached.image != null || cached.failedUntil > System.currentTimeMillis()))
			{
				deliver(callback, cached.image);
				return;
			}
			request = pending.get(key);
			if (request != null)
			{
				request.callbacks.add(callback);
				return;
			}
			request = new PendingIcon(key, callback);
			pending.put(key, request);
		}
		PendingIcon pendingIcon = request;
		Request httpRequest = new Request.Builder().url(parsed).get().build();
		Call call = client.newCall(httpRequest);
		synchronized (this)
		{
			if (stopped)
			{
				pending.remove(key);
				call.cancel();
				return;
			}
			pendingIcon.call = call;
		}
		call.enqueue(new Callback()
		{
			@Override
			public void onFailure(Call failedCall, IOException e)
			{
				if (!failedCall.isCanceled())
				{
					log.debug("Unable to load GpPilot item icon", e);
				}
				complete(pendingIcon, null);
			}

			@Override
			public void onResponse(Call responseCall, Response response)
			{
				BufferedImage image = null;
				try (Response closeableResponse = response)
				{
					ResponseBody body = closeableResponse.body();
					if (closeableResponse.isSuccessful() && body != null
						&& (body.contentLength() < 0 || body.contentLength() <= MAX_IMAGE_BYTES))
					{
						byte[] bytes = readBounded(body);
						if (bytes != null) image = decode(bytes);
					}
				}
				catch (IOException e)
				{
					log.debug("Unable to decode GpPilot item icon", e);
				}
				complete(pendingIcon, image);
			}
		});
	}

	public synchronized void cancelAll()
	{
		stopped = true;
		for (PendingIcon icon : pending.values())
		{
			if (icon.call != null) icon.call.cancel();
		}
		pending.clear();
		cache.clear();
	}

	private void complete(PendingIcon request, BufferedImage image)
	{
		List<java.util.function.Consumer<BufferedImage>> callbacks;
		synchronized (this)
		{
			if (stopped || pending.remove(request.key) != request) return;
			long failedUntil = image == null ? System.currentTimeMillis() + FAILURE_CACHE_MILLIS : 0;
			cache.put(request.key, new CachedIcon(image, failedUntil));
			while (cache.size() > MAX_CACHE_ENTRIES)
			{
				cache.remove(cache.keySet().iterator().next());
			}
			callbacks = new ArrayList<>(request.callbacks);
		}
		for (java.util.function.Consumer<BufferedImage> callback : callbacks)
		{
			deliver(callback, image);
		}
	}

	private static void deliver(java.util.function.Consumer<BufferedImage> callback, BufferedImage image)
	{
		if (image != null)
		{
			SwingUtilities.invokeLater(() -> callback.accept(image));
		}
	}

	private static byte[] readBounded(ResponseBody body) throws IOException
	{
		try (java.io.InputStream input = body.byteStream(); ByteArrayOutputStream output = new ByteArrayOutputStream())
		{
			byte[] buffer = new byte[8192];
			int total = 0;
			int count;
			while ((count = input.read(buffer)) != -1)
			{
				total += count;
				if (total > MAX_IMAGE_BYTES) return null;
				output.write(buffer, 0, count);
			}
			return output.toByteArray();
		}
	}

	private static BufferedImage decode(byte[] bytes) throws IOException
	{
		try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes)))
		{
			if (input == null) return null;
			java.util.Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) return null;
			ImageReader reader = readers.next();
			try
			{
				reader.setInput(input, true, true);
				int width = reader.getWidth(0);
				int height = reader.getHeight(0);
				if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) return null;
				return reader.read(0);
			}
			finally
			{
				reader.dispose();
			}
		}
	}

	private static final class CachedIcon
	{
		private final BufferedImage image;
		private final long failedUntil;

		private CachedIcon(BufferedImage image, long failedUntil)
		{
			this.image = image;
			this.failedUntil = failedUntil;
		}
	}

	private static final class PendingIcon
	{
		private final String key;
		private final List<java.util.function.Consumer<BufferedImage>> callbacks = new ArrayList<>();
		private Call call;

		private PendingIcon(String key, java.util.function.Consumer<BufferedImage> callback)
		{
			this.key = key;
			callbacks.add(callback);
		}
	}
}
