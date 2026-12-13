package com.gppilot.util;

import java.util.OptionalLong;
import org.junit.Test;
import static org.junit.Assert.*;

public class FormatTest
{
	@Test
	public void formatsShortAndExactMoneyWithoutDoubleTaxChanges()
	{
		assertEquals("950", Format.shortNumber(950));
		assertEquals("7.5k", Format.shortNumber(7_500));
		assertEquals("3.45m", Format.shortNumber(3_450_000));
		assertEquals("+86", Format.signedProfit(86));
		assertEquals("−86", Format.signedProfit(-86));
		assertEquals("2,410 gp", Format.exactGp(2410));
		assertEquals("3.6%", Format.percent(3.6));
	}

	@Test
	public void parsesCashSuffixesAndRejectsInvalidOrOutOfRangeValues()
	{
		assertEquals(OptionalLong.of(5_000_000), Format.parseCash("5m"));
		assertEquals(OptionalLong.of(250_000), Format.parseCash("250k"));
		assertEquals(OptionalLong.of(1_200_000_000L), Format.parseCash("1.2b"));
		assertEquals(OptionalLong.of(5_000_000), Format.parseCash("5,000,000"));
		assertEquals(OptionalLong.empty(), Format.parseCash("-1m"));
		assertEquals(OptionalLong.empty(), Format.parseCash("invalid"));
		assertEquals(OptionalLong.empty(), Format.parseCash("2147.483648b"));
		assertEquals(OptionalLong.empty(), Format.parseCash("1.5"));
		assertEquals(OptionalLong.empty(), Format.parseCash("5,00"));
	}

	@Test
	public void calculatesGeTaxWithMinimumAndPerItemCap()
	{
		assertEquals(0, Format.geTax(49));
		assertEquals(1, Format.geTax(99));
		assertEquals(50, Format.geTax(2_500));
		assertEquals(5_000_000, Format.geTax(500_000_000));
		assertEquals(5_000_000, Format.geTax(1_000_000_000));
	}
}
