package com.gppilot.ui;

import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.PriceItem;
import com.gppilot.slots.SlotSnapshot;
import com.gppilot.slots.SlotStatus;
import com.gppilot.slots.SlotTrackerService;
import com.gppilot.util.Format;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.BasicStroke;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.LinkBrowser;

public final class SlotCard extends JPanel
{
	private final GpPilotTheme theme;
	private final ItemManager itemManager;
	private final Runnable onChange;
	private SlotTrackerService.SlotDisplay display;
	private boolean offline;
	private boolean stale;
	private long offlineAt;
	private boolean expanded;
	private boolean hovered;
	private final SlotEllipsisLabel itemName = new SlotEllipsisLabel();
	private final JLabel icon = new JLabel();
	private final JPanel content = new JPanel(new BorderLayout(3, 3));

	public SlotCard(SlotTrackerService.SlotDisplay display, boolean offline, boolean stale, long offlineAt,
		GpPilotTheme theme, ItemManager itemManager, Runnable onChange)
	{
		this.theme = theme;
		this.itemManager = itemManager;
		this.onChange = onChange;
		setLayout(new BorderLayout());
		setOpaque(false);
		setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		update(display, offline, stale, offlineAt);
	}

	public int slot()
	{
		return display.slot;
	}

	public void update(SlotTrackerService.SlotDisplay updated, boolean isOffline, boolean oldPrices, long lastSeen)
	{
		display = updated;
		offline = isOffline;
		stale = oldPrices;
		offlineAt = lastSeen;
		removeAll();
		if (display.offer == null)
		{
			buildEmpty();
			revalidate();
			repaint();
			return;
		}
		buildOffer();
		revalidate();
		repaint();
	}

	public void setExpanded(boolean value)
	{
		expanded = value;
		buildOffer();
		revalidate();
		repaint();
	}

	private void buildEmpty()
	{
		setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
		setPreferredSize(new Dimension(0, GpPilotTheme.EMPTY_SLOT_HEIGHT));
		add(new JLabel("Slot " + (display.slot + 1) + " · empty")
		{
			@Override protected void paintComponent(Graphics graphics)
			{
				super.paintComponent(graphics);
			}
		});
	}

	private void buildOffer()
	{
		removeAll();
		setPreferredSize(new Dimension(0, expanded ? 230 : GpPilotTheme.SLOT_CARD_HEIGHT));
		setBorder(BorderFactory.createEmptyBorder(1, 4, 1, 4));
		if (display.status != null && display.status.needsAttention())
		{
			setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 3, 0, 0,
				attentionColor(display.status)), BorderFactory.createEmptyBorder(1, 1, 1, 4)));
		}
		add(iconComponent(), BorderLayout.WEST);
		content.setOpaque(false);
		content.removeAll();
		content.add(header(), BorderLayout.NORTH);
		JPanel rows = new JPanel(new BorderLayout(2, 2));
		rows.setOpaque(false);
		rows.add(priceRow(), BorderLayout.NORTH);
		rows.add(progressRow(), BorderLayout.CENTER);
		content.add(rows, BorderLayout.CENTER);
		JPanel body = new JPanel(new BorderLayout(0, 3));
		body.setOpaque(false);
		body.add(content, BorderLayout.NORTH);
		JLabel extra = extraLine();
		if (extra != null) body.add(extra, BorderLayout.CENTER);
		if (expanded) body.add(expandedDetails(), BorderLayout.SOUTH);
		add(body, BorderLayout.CENTER);
		setBackground(theme.CARD);
		installListeners(this);
	}

	private JPanel iconComponent()
	{
		JPanel well = new JPanel(new BorderLayout())
		{
			@Override protected void paintComponent(Graphics graphics)
			{
				Graphics2D g = (Graphics2D) graphics.create();
				try
				{
					g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
					g.setPaint(new java.awt.GradientPaint(0, 0, theme.ICON_WELL_TOP, 0, getHeight(),
						theme.ICON_WELL_BOTTOM));
					g.fillRoundRect(0, 0, getWidth(), getHeight(), theme.CONTROL_RADIUS, theme.CONTROL_RADIUS);
					g.setColor(theme.ICON_WELL_BORDER);
					g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
						theme.CONTROL_RADIUS, theme.CONTROL_RADIUS);
				}
				finally { g.dispose(); }
			}
		};
		well.setOpaque(false);
		well.setPreferredSize(new Dimension(GpPilotTheme.ICON_WELL_SIZE, GpPilotTheme.ICON_WELL_SIZE));
		icon.setHorizontalAlignment(JLabel.CENTER);
		icon.setVerticalAlignment(JLabel.CENTER);
		icon.setPreferredSize(new Dimension(32, 32));
		int quantity = display.offer.totalQuantity;
		AsyncBufferedImage image = itemManager.getImage(display.offer.itemId, Math.max(1, quantity), quantity > 1);
		image.addTo(icon);
		well.add(icon, BorderLayout.CENTER);
		return well;
	}

	private JPanel header()
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setOpaque(false);
		itemName.setFullText(slotHeading(display.slot, itemName()));
		itemName.setToolTipText(itemName.getText());
		itemName.setFont(theme.titleFont);
		itemName.setForeground(dimmed() ? theme.DISABLED : theme.PRIMARY);
		row.add(itemName, BorderLayout.CENTER);
		JLabel side = new JLabel(display.offer.isBuy ? "BUY" : "SELL");
		side.setFont(theme.smallFont);
		side.setForeground(display.offer.isBuy ? theme.PROFIT : theme.SELL_TEXT);
		side.setOpaque(true);
		side.setBackground(display.offer.isBuy ? theme.BUY_BG : theme.SELL_BG);
		side.setBorder(BorderFactory.createEmptyBorder(1, 4, 1, 4));
		row.add(side, BorderLayout.EAST);
		return row;
	}

	private JPanel priceRow()
	{
		JPanel row = new JPanel(new BorderLayout(2, 0));
		row.setOpaque(false);
		JLabel price = new JLabel("Your " + Format.exactNumber(display.offer.price));
		price.setFont(theme.bodyFont);
		price.setForeground(dimmed() ? theme.DISABLED : theme.BODY);
		row.add(price, BorderLayout.CENTER);
		SlotStatus status = display.status;
		JLabel pill = new JLabel(status == null ? "Waiting for prices" : status.label);
		pill.setFont(theme.smallFont);
		pill.setForeground(statusColor(status));
		pill.setOpaque(true);
		pill.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(statusColor(status)), BorderFactory.createEmptyBorder(1, 3, 1, 3)));
		pill.setToolTipText(status == null ? null : status.label);
		row.add(pill, BorderLayout.EAST);
		return row;
	}

	private JPanel progressRow()
	{
		JPanel row = new JPanel(new BorderLayout(2, 2));
		row.setOpaque(false);
		int total = display.offer.totalQuantity;
		int quantity = display.offer.quantitySold;
		JPanel marketAndCount = new JPanel(new BorderLayout(2, 0));
		marketAndCount.setOpaque(false);
		marketAndCount.add(marketRow(), BorderLayout.WEST);
		JLabel count = new JLabel(Format.exactNumber(quantity) + " / " + Format.exactNumber(total));
		count.setFont(theme.smallFont);
		count.setForeground(theme.SECONDARY);
		count.setHorizontalAlignment(JLabel.RIGHT);
		marketAndCount.add(count, BorderLayout.EAST);
		row.add(marketAndCount, BorderLayout.NORTH);
		int progress = total <= 0 ? 0 : (int) Math.round(quantity * 100.0 / total);
		row.add(new ProgressBar(theme, progress, display.offer.isBuy ? theme.PROFIT : theme.SELL_TEXT), BorderLayout.SOUTH);
		return row;
	}

	private JLabel marketRow()
	{
		PriceItem price = display.price;
		if (price == null)
		{
			JLabel unavailable = new JLabel("Market price unavailable");
			unavailable.setFont(theme.smallFont);
			unavailable.setForeground(dimmed() ? theme.DISABLED : theme.SECONDARY);
			return unavailable;
		}
		Long relevantMarket = price == null ? null : display.offer.isBuy
			? price.instantSellPrice : price.instantBuyPrice;
		Long tradeTime = price == null ? null : display.offer.isBuy
			? price.instantSellTime : price.instantBuyTime;
		String text = "Mkt " + Format.exactNumber(relevantMarket)
			+ " · " + Format.relativeTimeSeconds(tradeTime);
		if (offline) text += " · Last seen " + Format.relativeTime(Math.max(0, offlineAt));
		else if (display.status != null && display.status.kind == SlotStatus.Kind.LOW_ACTIVITY) text += " · Low activity";
		if (stale) text += " (old)";
		JLabel market = new JLabel(text);
		market.setFont(theme.smallFont);
		market.setForeground(dimmed() ? theme.DISABLED : theme.SECONDARY);
		market.setToolTipText(text);
		return market;
	}

	private String itemName()
	{
		return resolveItemName(display.price, display.offer);
	}

	static String resolveItemName(PriceItem price, SlotSnapshot offer)
	{
		if (price != null && price.name != null && !price.name.trim().isEmpty())
		{
			return price.name;
		}
		if (offer.itemName != null && !offer.itemName.trim().isEmpty())
		{
			return offer.itemName;
		}
		return "Item " + offer.itemId;
	}

	static String slotHeading(int slot, String name)
	{
		return "Slot " + (slot + 1) + " · " + name;
	}

	private JLabel extraLine()
	{
		SlotStatus status = display.status;
		String text = status == null ? null : status.moveWarning;
		Color color = theme.SECONDARY;
		if (status != null && status.moveWarning != null)
		{
			color = theme.WARNING;
		}
		if (display.offer.isBuy && display.price != null && display.price.instantBuyPrice != null)
		{
			long buyPrice = display.offer.price;
			if (!display.offer.isActive() && display.costBasis != null)
			{
				buyPrice = display.costBasis.averagePrice;
			}
			Long net = GeSlotInfoFormatter.projectedBuyNet(display.price, buyPrice);
			if (net != null)
			{
				text = appendDetail(text, "Sell now: " + Format.signedProfit(net) + " each after tax");
			}
		}
		else if (!display.offer.isBuy)
		{
			Long net = GeSlotInfoFormatter.projectedSellNet(display.offer.price, display.costBasis);
			if (net != null)
			{
				text = appendDetail(text, "Net after tax: " + Format.signedProfit(net) + " each");
			}
			else
			{
				long afterTax = display.offer.price - Format.geTax(display.offer.price);
				text = appendDetail(text, "After tax: " + Format.exactNumber(afterTax)
					+ " each · cost basis not tracked");
			}
		}
		if (text == null) return null;
		JLabel label = new JLabel(text);
		label.setFont(theme.smallFont);
		label.setForeground(color);
		return label;
	}

	private static String appendDetail(String existing, String detail)
	{
		return existing == null || existing.isEmpty() ? detail : existing + " · " + detail;
	}

	private JPanel expandedDetails()
	{
		JPanel panel = new JPanel(new BorderLayout(0, 3));
		panel.setOpaque(false);
		PriceItem price = display.price;
		SlotStatus status = display.status;
		String ref = status == null || status.referencePrice == null
			? "—" : Format.exactNumber(status.referencePrice);
		String move = status == null || status.movePercent == null
			? "—" : Format.percent(status.movePercent);
		String details = "Placed " + Format.relativeTime(display.offer.lastChangedMillis)
			+ " · Ref " + ref + " (" + move + ") · Tolerance " + Format.exactNumber(status == null ? null : status.tolerance)
			+ "\n5m " + Format.exactNumber(price == null ? null : price.averageBuyPrice5m) + " / "
			+ Format.exactNumber(price == null ? null : price.averageSellPrice5m) + " · 24h "
			+ Format.exactNumber(price == null ? null : price.averageBuyPrice24h) + " / "
			+ Format.exactNumber(price == null ? null : price.averageSellPrice24h)
			+ "\nVolume " + Format.exactNumber(price == null ? null : price.volume5m) + " / "
			+ Format.exactNumber(price == null ? null : price.volume24h)
			+ " · Limit " + Format.exactNumber(price == null ? null : price.buyLimit4h)
			+ " · Spent " + Format.exactGp(display.offer.spent);
		JLabel line = new JLabel("<html>" + details.replace("\n", "<br>") + "</html>");
		line.setFont(theme.smallFont);
		line.setForeground(theme.SECONDARY);
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		actions.setOpaque(false);
		JButton open = new JButton("Open on GpPilot");
		open.setFont(theme.smallFont);
		open.addActionListener(event -> LinkBrowser.browse(GpPilotClient.resolveItemUrl(price == null ? null : price.itemPath)));
		JButton wiki = new JButton("OSRS Wiki");
		wiki.setFont(theme.smallFont);
		wiki.addActionListener(event -> LinkBrowser.browse(
			"https://oldschool.runescape.wiki/w/Special:Lookup?type=item&id=" + display.offer.itemId));
		actions.add(open);
		actions.add(wiki);
		panel.add(line, BorderLayout.CENTER);
		panel.add(actions, BorderLayout.SOUTH);
		return panel;
	}

	private void showPopup(MouseEvent event)
	{
		JPopupMenu popup = new JPopupMenu();
		addMenu(popup, "Open on GpPilot", () -> LinkBrowser.browse(
			GpPilotClient.resolveItemUrl(display.price == null ? null : display.price.itemPath)));
		addMenu(popup, "Open on OSRS Wiki", () -> LinkBrowser.browse(
			"https://oldschool.runescape.wiki/w/Special:Lookup?type=item&id=" + display.offer.itemId));
		addMenu(popup, "Copy item name", () -> copyToClipboard(itemName.getText()));
		Long market = display.offer.isBuy
			? display.price == null ? null : display.price.instantSellPrice
			: display.price == null ? null : display.price.instantBuyPrice;
		addMenu(popup, "Copy market price", () -> {
			if (market != null) copyToClipboard(Long.toString(market));
		});
		popup.show(this, event.getX(), event.getY());
	}

	private void installListeners(Component component)
	{
		component.removeMouseListener(mouse);
		component.addMouseListener(mouse);
		if (component instanceof java.awt.Container)
		{
			for (Component child : ((java.awt.Container) component).getComponents()) installListeners(child);
		}
	}

	private final MouseAdapter mouse = new MouseAdapter()
	{
		@Override public void mouseClicked(MouseEvent event)
		{
			if (SwingUtilities.isRightMouseButton(event))
			{
				if (display.offer != null) showPopup(event);
			}
			else if (display.offer != null && event.getClickCount() == 1)
			{
				onChange.run();
			}
		}
		@Override public void mouseEntered(MouseEvent event) { hovered = true; repaint(); }
		@Override public void mouseExited(MouseEvent event) { hovered = false; repaint(); }
	};

	private boolean dimmed()
	{
		return offline || display.status != null
			&& (display.status.kind == SlotStatus.Kind.COMPLETE || display.status.kind == SlotStatus.Kind.CANCELLED);
	}

	private Color statusColor(SlotStatus status)
	{
		return theme.slotStatusColor(status);
	}

	private Color attentionColor(SlotStatus status)
	{
		return status.kind == SlotStatus.Kind.OUTBID || status.kind == SlotStatus.Kind.UNDERCUT
			? theme.LOSS : theme.WARNING;
	}

	private static void addMenu(JPopupMenu popup, String text, Runnable action)
	{
		JMenuItem item = new JMenuItem(text);
		item.addActionListener(event -> action.run());
		popup.add(item);
	}

	private static void copyToClipboard(String value)
	{
		java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
			new java.awt.datatransfer.StringSelection(value), null);
	}

	private static final class SlotEllipsisLabel extends JLabel
	{
		private String fullText = "";

		private void setFullText(String value)
		{
			fullText = value;
			setText(value);
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			String visible = fullText;
			int available = Math.max(0, getWidth() - getInsets().left - getInsets().right);
			java.awt.FontMetrics metrics = graphics.getFontMetrics(getFont());
			while (!visible.isEmpty() && metrics.stringWidth(visible) > available)
			{
				visible = visible.substring(0, visible.length() - 1);
			}
			if (!visible.equals(fullText)) visible = visible.isEmpty() ? "…" : visible + "…";
			if (!visible.equals(getText())) setText(visible);
			super.paintComponent(graphics);
		}
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		if (display.offer == null)
		{
			Graphics2D g = (Graphics2D) graphics.create();
			try
			{
				g.setColor(theme.DISABLED);
				g.setFont(theme.smallFont);
				g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND,
					10f, new float[]{3f, 3f}, 0f));
				g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
				g.drawString("Slot " + (display.slot + 1) + " · empty", 8, 18);
			}
			finally { g.dispose(); }
			return;
		}
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(hovered ? theme.HOVER : theme.CARD);
			g.fillRoundRect(0, 0, getWidth(), getHeight(), theme.CARD_RADIUS, theme.CARD_RADIUS);
			g.setColor(expanded ? theme.EXPANDED_BORDER : theme.BORDER);
			g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
				theme.CARD_RADIUS, theme.CARD_RADIUS);
		}
		finally { g.dispose(); }
		super.paintComponent(graphics);
	}
}
