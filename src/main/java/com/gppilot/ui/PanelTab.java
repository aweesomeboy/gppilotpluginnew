package com.gppilot.ui;

import com.gppilot.api.GpPilotClient;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;

public final class PanelTab extends JButton
{
	private final GpPilotClient.Tab tab;
	private final GpPilotTheme theme;
	private final AsyncBufferedImage itemIcon;
	private final JLabel imageObserver = new JLabel()
	{
		@Override public void repaint()
		{
			PanelTab.this.repaint();
		}

		@Override public void repaint(long tm, int x, int y, int width, int height)
		{
			PanelTab.this.repaint();
		}
	};
	private boolean selected;
	private String badge;

	public PanelTab(GpPilotClient.Tab tab, String label, GpPilotTheme theme, ItemManager itemManager,
		Runnable action)
	{
		this.tab = tab;
		this.theme = theme;
		this.itemIcon = tab == GpPilotClient.Tab.FLIPS ? itemManager.getImage(ItemID.COINS)
			: tab == GpPilotClient.Tab.ALCH ? itemManager.getImage(ItemID.NATURERUNE) : null;
		if (itemIcon != null) itemIcon.addTo(imageObserver);
		setText(label);
		setHorizontalAlignment(SwingConstants.CENTER);
		setVerticalAlignment(SwingConstants.CENTER);
		setFont(theme.smallFont);
		setForeground(theme.SECONDARY);
		setFocusPainted(false);
		setContentAreaFilled(false);
		setBorderPainted(false);
		setPreferredSize(new Dimension(0, 40));
		addActionListener(event -> action.run());
	}

	public void setSelectedTab(boolean value)
	{
		selected = value;
		setForeground(value ? theme.PRIMARY : theme.SECONDARY);
		repaint();
	}

	public void setBadgeText(String value, boolean warning)
	{
		badge = value;
		putClientProperty("warningBadge", warning);
		repaint();
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			if (selected)
			{
				g.setColor(theme.TAB_HIGHLIGHT);
				g.fillRect(0, 0, getWidth(), getHeight());
			}
			int iconX = (getWidth() - GpPilotTheme.TAB_ICON_SIZE) / 2;
			int iconY = 3;
			drawTabIcon(g, iconX, iconY);
			g.setFont(getFont());
			g.setColor(isEnabled() ? getForeground() : theme.DISABLED);
			FontMetrics metrics = g.getFontMetrics();
			String label = getText();
			g.drawString(label, (getWidth() - metrics.stringWidth(label)) / 2, getHeight() - 7);
			if (badge != null)
			{
				boolean warning = Boolean.TRUE.equals(getClientProperty("warningBadge"));
				g.setColor(warning ? theme.LOSS : theme.ACCENT);
				int bx = Math.min(getWidth() - 14, iconX + GpPilotTheme.TAB_ICON_SIZE - 3);
				g.fillOval(bx, 0, 14, 14);
				g.setColor(warning ? theme.PRIMARY : theme.BADGE_TEXT);
				g.setFont(theme.smallFont);
				FontMetrics badgeMetrics = g.getFontMetrics();
				g.drawString(badge, bx + (14 - badgeMetrics.stringWidth(badge)) / 2, 10);
			}
			if (selected)
			{
				g.setColor(theme.HIGHLIGHT);
				g.fillRect(0, getHeight() - 2, getWidth(), 2);
			}
		}
		finally
		{
			g.dispose();
		}
	}

	private void drawTabIcon(Graphics2D g, int x, int y)
	{
		if (tab == GpPilotClient.Tab.FLIPS || tab == GpPilotClient.Tab.ALCH)
		{
			java.awt.Composite oldComposite = g.getComposite();
			if (!selected) g.setComposite(java.awt.AlphaComposite.getInstance(
				java.awt.AlphaComposite.SRC_OVER, 0.55f));
			g.drawImage(itemIcon, x, y, GpPilotTheme.TAB_ICON_SIZE, GpPilotTheme.TAB_ICON_SIZE, null);
			g.setComposite(oldComposite);
			return;
		}
		g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		if (tab == GpPilotClient.Tab.FLUX)
		{
			g.setColor(selected ? theme.PROFIT : theme.DISABLED);
			g.drawPolyline(new int[]{x + 1, x + 5, x + 9, x + 13, x + 17},
				new int[]{y + 14, y + 10, y + 12, y + 4, y + 7}, 5);
		}
		else if (tab == GpPilotClient.Tab.SLOTS)
		{
			g.setColor(selected ? theme.HIGHLIGHT : theme.DISABLED);
			g.drawRoundRect(x + 2, y + 3, 14, 12, 3, 3);
			g.drawLine(x + 5, y + 7, x + 13, y + 7);
			g.drawLine(x + 5, y + 11, x + 13, y + 11);
		}
		else if (tab == GpPilotClient.Tab.PLAN)
		{
			g.setColor(selected ? theme.HIGHLIGHT : theme.DISABLED);
			g.drawRoundRect(x + 3, y + 2, 12, 15, 2, 2);
			g.drawLine(x + 6, y + 6, x + 12, y + 6);
			g.drawLine(x + 6, y + 9, x + 12, y + 9);
			g.drawLine(x + 6, y + 12, x + 10, y + 12);
		}
		else
		{
			g.setColor(selected ? theme.HIGHLIGHT : theme.DISABLED);
			g.drawArc(x + 3, y + 4, 12, 12, 180, 180);
			g.drawLine(x + 2, y + 10, x + 16, y + 10);
			g.fillOval(x + 7, y + 15, 4, 2);
			g.drawLine(x + 5, y + 5, x + 3, y + 2);
			g.drawLine(x + 13, y + 5, x + 15, y + 2);
		}
	}
}
