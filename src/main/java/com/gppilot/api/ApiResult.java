package com.gppilot.api;

import java.util.Collections;
import java.util.List;

public final class ApiResult<T>
{
	public enum Kind
	{
		SUCCESS, BAD_REQUEST, NOT_FOUND, RATE_LIMITED, UNAVAILABLE, NETWORK_ERROR
	}

	private final Kind kind;
	private final T value;
	private final List<String> details;
	private final Throwable error;
	private final long retryAfterMillis;
	private final boolean cached;
	private final boolean staleCache;

	private ApiResult(Kind kind, T value, List<String> details, Throwable error, long retryAfterMillis,
		boolean cached, boolean staleCache)
	{
		this.kind = kind;
		this.value = value;
		this.details = details == null ? Collections.emptyList() : Collections.unmodifiableList(details);
		this.error = error;
		this.retryAfterMillis = retryAfterMillis;
		this.cached = cached;
		this.staleCache = staleCache;
	}

	public static <T> ApiResult<T> success(T value) { return new ApiResult<>(Kind.SUCCESS, value, null, null, 0, false, false); }
	public static <T> ApiResult<T> cached(T value, boolean stale)
	{
		return new ApiResult<>(Kind.SUCCESS, value, null, null, 0, true, stale);
	}
	public static <T> ApiResult<T> badRequest(List<String> details) { return new ApiResult<>(Kind.BAD_REQUEST, null, details, null, 0, false, false); }
	public static <T> ApiResult<T> notFound() { return new ApiResult<>(Kind.NOT_FOUND, null, null, null, 0, false, false); }
	public static <T> ApiResult<T> rateLimited(long retryAfterMillis) { return new ApiResult<>(Kind.RATE_LIMITED, null, null, null, retryAfterMillis, false, false); }
	public static <T> ApiResult<T> unavailable() { return new ApiResult<>(Kind.UNAVAILABLE, null, null, null, 0, false, false); }
	public static <T> ApiResult<T> networkError(Throwable error) { return new ApiResult<>(Kind.NETWORK_ERROR, null, null, error, 0, false, false); }

	public Kind getKind() { return kind; }
	public T getValue() { return value; }
	public List<String> getDetails() { return details; }
	public Throwable getError() { return error; }
	public long getRetryAfterMillis() { return retryAfterMillis; }
	public boolean isCached() { return cached; }
	public boolean isStaleCache() { return staleCache; }
	public boolean isSuccess() { return kind == Kind.SUCCESS; }
}
