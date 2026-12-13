package com.gppilot.ui;

import java.awt.Dimension;
import java.awt.Graphics;
import javax.swing.JComponent;

public final class ConfidenceBar extends JComponent
{
	private final Integer confidence;
	private final GpPilotTheme theme;

	public ConfidenceBar(Integer confidence, GpPilotTheme theme)
	{
		this.confidence = confidence;
		this.theme = theme;
		setPreferredSize(new Dimension(34, 5));
		setMinimumSize(new Dimension(34, 5));
		setMaximumSize(new Dimension(34, 5));
		setToolTipText(confidence == null ? "Confidence unavailable" : "Confidence " + confidence + "/100");
		setOpaque(false);
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		super.paintComponent(graphics);
		int filled = confidence == null ? 0 : Math.max(0, Math.min(5, (int) Math.round(confidence / 20.0)));
		java.awt.Color color = confidence == null ? theme.BORDER
			: confidence >= 80 ? theme.PROFIT : confidence >= 50 ? theme.WARNING : theme.LOSS;
		for (int i = 0; i < 5; i++)
		{
			graphics.setColor(i < filled ? color : theme.BORDER);
			graphics.fillRoundRect(i * 7, 0, 6, 5, 2, 2);
		}
	}
}
