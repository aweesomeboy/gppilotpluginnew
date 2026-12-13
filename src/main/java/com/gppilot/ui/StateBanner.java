package com.gppilot.ui;

import java.awt.BorderLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

public final class StateBanner extends JPanel
{
	public StateBanner(String title, List<String> details, boolean warning, Runnable retry, GpPilotTheme theme)
	{
		super(new BorderLayout(GpPilotTheme.SMALL_GAP, GpPilotTheme.SMALL_GAP));
		setOpaque(false);
		setBackground(warning ? theme.WARNING_BACKGROUND : theme.ERROR_BACKGROUND);
		setForeground(warning ? theme.WARNING : theme.ERROR);
		setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 7, 5, 7));
		JLabel label = new JLabel(title);
		label.setForeground(warning ? theme.WARNING : theme.ERROR);
		label.setFont(theme.titleFont);
		JLabel message = new JLabel(details != null && !details.isEmpty()
			? String.join(" · ", details) : warning ? "Last good data kept" : "Showing your last results");
		message.setForeground(theme.SECONDARY);
		message.setFont(theme.smallFont);
		JPanel text = new JPanel();
		text.setOpaque(false);
		text.setLayout(new javax.swing.BoxLayout(text, javax.swing.BoxLayout.Y_AXIS));
		text.add(label);
		text.add(message);
		add(text, BorderLayout.CENTER);
		if (retry != null)
		{
			JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
			actions.setOpaque(false);
			JButton button = new JButton("Retry");
			button.setFont(theme.smallFont);
			button.setForeground(theme.ACCENT);
			button.addActionListener(event -> retry.run());
			actions.add(button);
			add(actions, BorderLayout.EAST);
		}
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(getBackground());
			g.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
			g.setColor(getForeground());
			g.fillRoundRect(0, 0, 3, getHeight(), 4, 4);
		}
		finally { g.dispose(); }
		super.paintComponent(graphics);
	}
}
