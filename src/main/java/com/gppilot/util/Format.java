package com.gppilot.util;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public final class Format
{
	private static final long MAX_CASH = 2_147_483_647L * 1000L;
	private static final long MAX_GE_TAX = 5_000_000L;
	private static final ThreadLocal<NumberFormat> EXACT = ThreadLocal.withInitial(() -> NumberFormat.getIntegerInstance(Locale.US));
	private static final ThreadLocal<DecimalFormat> SHORT = ThreadLocal.withInitial(
		() -> new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US)));
	private static final ThreadLocal<DecimalFormat> ONE_DECIMAL = ThreadLocal.withInitial(
		() -> new DecimalFormat("0.0", DecimalFormatSymbols.getInstance(Locale.US)));
	private static final Pattern CASH_VALUE = Pattern.compile("(?:\\d+|\\d{1,3}(?:,\\d{3})+)(?:\\.\\d+)?");

	private Format()
	{
	}

	public static String shortNumber(Number value)
	{
		if (value == null)
		{
			return "—";
		}
		double number = value.doubleValue();
		double absolute = Math.abs(number);
		if (absolute >= 1_000_000_000d)
		{
			return SHORT.get().format(number / 1_000_000_000d) + "b";
		}
		if (absolute >= 1_000_000d)
		{
			return SHORT.get().format(number / 1_000_000d) + "m";
		}
		if (absolute >= 1_000d)
		{
			return SHORT.get().format(number / 1_000d) + "k";
		}
		return EXACT.get().format(value.longValue());
	}

	public static String signedProfit(Number value)
	{
		if (value == null)
		{
			return "—";
		}
		double number = value.doubleValue();
		return (number < 0 ? "−" : "+") + shortNumber(Math.abs(number));
	}

	public static String exactGp(Number value)
	{
		return value == null ? "—" : EXACT.get().format(value.longValue()) + " gp";
	}

	public static String exactNumber(Number value)
	{
		return value == null ? "—" : EXACT.get().format(value.longValue());
	}

	public static long geTax(long price)
	{
		return price < 50 ? 0 : Math.min(price / 50, MAX_GE_TAX);
	}

	public static String percent(Number value)
	{
		return value == null ? "—" : ONE_DECIMAL.get().format(value.doubleValue()) + "%";
	}

	public static String spike(Number value)
	{
		return value == null ? "—" : ONE_DECIMAL.get().format(value.doubleValue()) + "×";
	}

	public static String relativeTime(long timestampMillis)
	{
		long elapsed = Math.max(0, System.currentTimeMillis() - timestampMillis);
		long seconds = TimeUnit.MILLISECONDS.toSeconds(elapsed);
		if (seconds < 10)
		{
			return "just now";
		}
		if (seconds < 60)
		{
			return seconds + "s ago";
		}
		long minutes = TimeUnit.SECONDS.toMinutes(seconds);
		if (minutes < 60)
		{
			return minutes + "m ago";
		}
		long hours = TimeUnit.MINUTES.toHours(minutes);
		if (hours < 24)
		{
			return hours + "h ago";
		}
		return TimeUnit.HOURS.toDays(hours) + "d ago";
	}

	public static OptionalLong parseCash(String input)
	{
		if (input == null || input.trim().isEmpty())
		{
			return OptionalLong.empty();
		}
		String value = input.trim().toLowerCase(Locale.ROOT).replace(" ", "");
		BigDecimal multiplier = BigDecimal.ONE;
		char last = value.charAt(value.length() - 1);
		if (last == 'k' || last == 'm' || last == 'b')
		{
			value = value.substring(0, value.length() - 1);
			multiplier = last == 'k' ? BigDecimal.valueOf(1_000L)
				: last == 'm' ? BigDecimal.valueOf(1_000_000L) : BigDecimal.valueOf(1_000_000_000L);
		}
		if (!CASH_VALUE.matcher(value).matches())
		{
			return OptionalLong.empty();
		}
		try
		{
			BigDecimal parsed = new BigDecimal(value.replace(",", "")).multiply(multiplier);
			if (parsed.signum() < 0 || parsed.compareTo(BigDecimal.valueOf(MAX_CASH)) > 0)
			{
				return OptionalLong.empty();
			}
			return OptionalLong.of(parsed.longValueExact());
		}
		catch (NumberFormatException | ArithmeticException e)
		{
			return OptionalLong.empty();
		}
	}

	public static String relativeTimeSeconds(Long unixSeconds)
	{
		return unixSeconds == null ? "—" : relativeTime(TimeUnit.SECONDS.toMillis(unixSeconds));
	}
}
