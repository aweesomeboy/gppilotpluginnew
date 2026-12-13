package com.gppilot.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import javax.swing.JPanel;
import javax.swing.border.LineBorder;

public final class SkeletonCard extends JPanel
{
	public SkeletonCard(GpPilotTheme theme)
	{
		setBackground(theme.CARD);
		setBorder(new LineBorder(theme.BORDER, theme.BORDER_WIDTH));
		setPreferredSize(new Dimension(Integer.MAX_VALUE, theme.CARD_HEIGHT));
		setMinimumSize(new Dimension(0, theme.CARD_HEIGHT));
		setMaximumSize(new Dimension(Integer.MAX_VALUE, theme.CARD_HEIGHT));
		setLayout(new BorderLayout(6, 0));
		JPanel icon = new JPanel();
		icon.setBackground(theme.PLACEHOLDER);
		icon.setPreferredSize(new Dimension(theme.ICON_SIZE, theme.ICON_SIZE));
		add(icon, BorderLayout.WEST);
		JPanel bars = new JPanel(new GridLayout(3, 1, 0, 4));
		bars.setOpaque(false);
		JPanel name = bar(theme.PLACEHOLDER, 18);
		JPanel price = bar(theme.PLACEHOLDER, 14);
		JPanel meta = bar(theme.PLACEHOLDER, 10);
		bars.add(name);
		bars.add(price);
		bars.add(meta);
		add(bars, BorderLayout.CENTER);
	}

	private static JPanel bar(java.awt.Color color, int height)
	{
		JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		bar.setOpaque(false);
		JPanel fill = new JPanel();
		fill.setBackground(color);
		fill.setPreferredSize(new Dimension(height == 18 ? 150 : height == 14 ? 190 : 110, height));
		bar.add(fill);
		return bar;
	}
}
