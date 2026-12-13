package com.gppilot.api;

import java.util.Collections;
import java.util.List;

public final class ApiResult<T>
{
	public enum Kind
	{
		SUCCESS, BAD_REQUEST, UNAVAILABLE, NETWORK_ERROR
	}

	private final Kind kind;
	private final T value;
	private final List<String> details;
	private final Throwable error;

	private ApiResult(Kind kind, T value, List<String> details, Throwable error)
	{
		this.kind = kind;
		this.value = value;
		this.details = details == null ? Collections.emptyList() : Collections.unmodifiableList(details);
		this.error = error;
	}

	public static <T> ApiResult<T> success(T value) { return new ApiResult<>(Kind.SUCCESS, value, null, null); }
	public static <T> ApiResult<T> badRequest(List<String> details) { return new ApiResult<>(Kind.BAD_REQUEST, null, details, null); }
	public static <T> ApiResult<T> unavailable() { return new ApiResult<>(Kind.UNAVAILABLE, null, null, null); }
	public static <T> ApiResult<T> networkError(Throwable error) { return new ApiResult<>(Kind.NETWORK_ERROR, null, null, error); }

	public Kind getKind() { return kind; }
	public T getValue() { return value; }
	public List<String> getDetails() { return details; }
	public Throwable getError() { return error; }
	public boolean isSuccess() { return kind == Kind.SUCCESS; }
}
