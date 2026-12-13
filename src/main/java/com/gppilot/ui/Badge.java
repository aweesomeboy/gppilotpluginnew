package com.gppilot.ui;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JLabel;
import javax.swing.SwingConstants;

public final class Badge extends JLabel
{
	public Badge(String text, Color foreground, Color background, GpPilotTheme theme)
	{
		super(text, SwingConstants.CENTER);
		setFont(theme.smallFont);
		setForeground(foreground);
		setBackground(background);
		setOpaque(false);
		setBorder(javax.swing.BorderFactory.createEmptyBorder(1, 3, 1, 3));
		setToolTipText(text);
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(getBackground());
			g.fillRoundRect(0, 0, getWidth(), getHeight(), 6, 6);
		}
		finally { g.dispose(); }
		super.paintComponent(graphics);
	}
}
