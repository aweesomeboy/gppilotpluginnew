package com.gppilot.ui;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JComponent;

public final class ProgressBar extends JComponent
{
	private final GpPilotTheme theme;
	private int value;
	private java.awt.Color fill;

	public ProgressBar(GpPilotTheme theme, int value, java.awt.Color fill)
	{
		this.theme = theme;
		this.value = Math.max(0, Math.min(100, value));
		this.fill = fill;
		setPreferredSize(new Dimension(0, 6));
		setMinimumSize(new Dimension(0, 6));
		setToolTipText(this.value + "% complete");
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int width = getWidth();
			int height = getHeight();
			g.setColor(theme.INPUT_BORDER);
			g.fillRoundRect(0, 0, width, height, height, height);
			g.setColor(fill);
			int filled = (int) Math.round(width * value / 100.0);
			if (filled > 0) g.fillRoundRect(0, 0, filled, height, height, height);
		}
		finally
		{
			g.dispose();
		}
	}
}
