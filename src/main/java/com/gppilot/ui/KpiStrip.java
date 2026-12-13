package com.gppilot.ui;

import java.awt.Color;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

public final class KpiStrip extends JPanel
{
	private final GpPilotTheme theme;
	private final JLabel[] labels = new JLabel[3];
	private final JLabel[] values = new JLabel[3];

	public KpiStrip(GpPilotTheme theme)
	{
		super(new GridLayout(1, 3, 4, 0));
		this.theme = theme;
		setOpaque(false);
		for (int i = 0; i < 3; i++)
		{
			JPanel tile = new JPanel(new GridLayout(2, 1, 0, 0))
			{
				@Override protected void paintComponent(java.awt.Graphics graphics)
				{
					java.awt.Graphics2D g = (java.awt.Graphics2D) graphics.create();
					try
					{
						g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
							java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
						g.setColor(theme.CARD);
						g.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
						g.setColor(theme.BORDER);
						g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
					}
					finally { g.dispose(); }
				}
			};
			tile.setOpaque(false);
			tile.setBorder(BorderFactory.createEmptyBorder(3, 5, 3, 5));
			labels[i] = new JLabel("—");
			labels[i].setFont(theme.smallFont);
			labels[i].setForeground(theme.SECONDARY);
			values[i] = new JLabel("—");
			values[i].setFont(theme.kpiFont);
			values[i].setForeground(theme.DISABLED);
			tile.add(labels[i]);
			tile.add(values[i]);
			add(tile);
		}
	}

	public void setMetrics(String[] newLabels, String[] newValues, Color[] colors)
	{
		for (int i = 0; i < 3; i++)
		{
			labels[i].setText(newLabels[i]);
			values[i].setText(newValues[i] == null || newValues[i].isEmpty() ? "—" : newValues[i]);
			values[i].setForeground(colors[i]);
		}
		revalidate();
		repaint();
	}
}
