package com.gppilot.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemManager;

public final class HeaderBar extends JPanel
{
	private final GpPilotTheme theme;
	private final JLabel updated = new JLabel("Waiting");
	private final StatusDot dot;
	private final JButton refresh = new JButton("⟳");
	private final Timer timer;
	private final JPanel statusChip;
	private long lastUpdated;
	private boolean failed;
	private boolean loading;
	private long manualReadyAt;
	private int spin;

	public HeaderBar(GpPilotTheme theme, ItemManager itemManager, Runnable refreshAction)
	{
		super(new BorderLayout(6, 0));
		this.theme = theme;
		setOpaque(false);
		setBackground(theme.HEADER_BOTTOM);
		setBorder(BorderFactory.createEmptyBorder(5, 6, 5, 6));
		setPreferredSize(new Dimension(0, theme.HEADER_HEIGHT + 10));
		JPanel identity = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
		identity.setOpaque(false);
		JPanel logo = new JPanel()
		{
			@Override protected void paintComponent(Graphics graphics)
			{
				Graphics2D g = (Graphics2D) graphics.create();
				try
				{
					g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
					g.setPaint(new java.awt.GradientPaint(0, 0, theme.HIGHLIGHT, 0, getHeight(),
						theme.LOGO_BOTTOM));
					g.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
					java.awt.Image coin = itemManager.getImage(ItemID.COINS);
					g.drawImage(coin, 3, 3, getWidth() - 6, getHeight() - 6, null);
				}
				finally { g.dispose(); }
			}
		};
		logo.setOpaque(false);
		logo.setPreferredSize(new Dimension(GpPilotTheme.LOGO_TILE_SIZE, GpPilotTheme.LOGO_TILE_SIZE));
		identity.add(logo);
		JPanel titleStack = new JPanel();
		titleStack.setOpaque(false);
		titleStack.setLayout(new javax.swing.BoxLayout(titleStack, javax.swing.BoxLayout.Y_AXIS));
		JLabel title = new JLabel("GpPilot");
		title.setFont(theme.titleFont);
		title.setForeground(theme.HIGHLIGHT);
		JLabel subtitle = new JLabel("GE flipping assistant");
		subtitle.setFont(theme.smallFont);
		subtitle.setForeground(theme.SECONDARY);
		titleStack.add(title);
		titleStack.add(subtitle);
		identity.add(titleStack);
		add(identity, BorderLayout.WEST);
		JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 3, 0));
		right.setOpaque(false);
		dot = new StatusDot(theme);
		statusChip = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
		statusChip.setOpaque(true);
		statusChip.setBackground(theme.CARD);
		statusChip.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(theme.INPUT_BORDER),
			BorderFactory.createEmptyBorder(0, 4, 0, 4)));
		statusChip.add(dot);
		updated.setFont(theme.smallFont);
		updated.setForeground(theme.SECONDARY);
		statusChip.add(updated);
		right.add(statusChip);
		refresh.setFont(theme.bodyFont);
		refresh.setToolTipText("Refresh now");
		refresh.setPreferredSize(new Dimension(22, 22));
		refresh.setMargin(new java.awt.Insets(0, 1, 0, 1));
		refresh.setBackground(theme.CARD);
		refresh.setForeground(theme.BODY);
		refresh.setBorder(BorderFactory.createLineBorder(theme.INPUT_BORDER));
		refresh.addActionListener(event -> {
			manualReadyAt = System.currentTimeMillis() + 5_000L;
			refreshAction.run();
			refresh.setEnabled(false);
		});
		right.add(refresh);
		add(right, BorderLayout.EAST);
		timer = new Timer(250, event -> update());
		timer.start();
	}

	public void setLoading(boolean value)
	{
		loading = value;
		refresh.setEnabled(!loading && System.currentTimeMillis() >= manualReadyAt);
		if (loading) timer.start();
	}

	public void setUpdated(long epochMillis)
	{
		lastUpdated = epochMillis;
		failed = false;
		update();
	}

	public void setFailed(boolean value)
	{
		failed = value;
		update();
	}

	public void dispose()
	{
		timer.stop();
	}

	private void update()
	{
		long now = System.currentTimeMillis();
		long age = lastUpdated == 0 ? Long.MAX_VALUE : Math.max(0, now - lastUpdated);
		dot.setColor(loading && lastUpdated == 0 ? theme.DISABLED : failed || age > 10 * 60_000L ? theme.ERROR_DOT
			: age > 3 * 60_000L ? theme.STALE : theme.LIVE);
		updated.setText(lastUpdated == 0 ? loading ? "Loading…" : "Waiting"
			: age > 10 * 60_000L ? com.gppilot.util.Format.relativeTime(lastUpdated) + " old"
				: com.gppilot.util.Format.relativeTime(lastUpdated));
		if (loading)
		{
			spin = (spin + 1) % 4;
			refresh.setText(new String[]{"↻", "⟳", "↺", "⟲"}[spin]);
			refresh.setEnabled(false);
		}
		else
		{
			refresh.setText("↻");
			refresh.setEnabled(now >= manualReadyAt);
		}
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setPaint(new java.awt.GradientPaint(0, 0, theme.HEADER_TOP, 0, getHeight(), theme.HEADER_BOTTOM));
			g.fillRect(0, 0, getWidth(), getHeight());
		}
		finally { g.dispose(); }
		super.paintComponent(graphics);
	}

	private static final class StatusDot extends JLabel
	{
		private final GpPilotTheme theme;
		private StatusDot(GpPilotTheme theme)
		{
			this.theme = theme;
			setPreferredSize(new Dimension(8, 8));
		}
		private void setColor(java.awt.Color color) { setForeground(color); repaint(); }
		@Override
		protected void paintComponent(java.awt.Graphics graphics)
		{
			graphics.setColor(getForeground() == null ? theme.DISABLED : getForeground());
			graphics.fillOval(0, 0, 8, 8);
		}
	}
}
