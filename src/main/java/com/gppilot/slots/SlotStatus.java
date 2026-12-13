package com.gppilot.slots;

public final class SlotStatus
{
	public enum Kind
	{
		COMPETITIVE, OUTBID, OVERPAYING, UNDERCUT, UNDERPRICED, LOW_ACTIVITY, COMPLETE, CANCELLED, UNKNOWN
	}

	public final Kind kind;
	public final long tolerance;
	public final Long marketReferencePrice;
	public final Long referencePrice;
	public final Double movePercent;
	public final String moveWarning;
	public final String label;

	public SlotStatus(Kind kind, long tolerance, Long marketReferencePrice, Long referencePrice,
		Double movePercent, String moveWarning, String label)
	{
		this.kind = kind;
		this.tolerance = tolerance;
		this.marketReferencePrice = marketReferencePrice;
		this.referencePrice = referencePrice;
		this.movePercent = movePercent;
		this.moveWarning = moveWarning;
		this.label = label;
	}

	public boolean needsAttention()
	{
		return kind == Kind.OUTBID || kind == Kind.UNDERCUT || kind == Kind.OVERPAYING
			|| kind == Kind.UNDERPRICED || moveWarning != null;
	}
}
