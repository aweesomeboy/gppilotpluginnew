package com.gppilot.ui;

import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.AlertItem;
import com.gppilot.api.dto.AlchItem;
import com.gppilot.api.dto.FlipItem;
import com.gppilot.api.dto.FluxItem;
import com.gppilot.util.Format;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.LinkBrowser;

public final class ResultCard extends JPanel
{
	private final GpPilotTheme theme;
	private final ItemManager itemManager;
	private final ItemIconLoader iconLoader;
	private final GpPilotClient.Tab tab;
	private final JLabel icon = new JLabel();
	private final EllipsisLabel name = new EllipsisLabel();
	private final ShadowLabel mainValue = new ShadowLabel();
	private final JPanel iconWell;
	private final JPanel details = new JPanel(new BorderLayout(4, 4));
	private final boolean alert;
	private final BiConsumer<Integer, Boolean> onAlertFilter;
	private final BiConsumer<Integer, String> onSearchInGrandExchange;
	private final Consumer<ResultCard> onExpand;
	private Object item;
	private boolean expanded;
	private long cash;
	private final long receivedAt = System.currentTimeMillis();
	private boolean unseen;
	private boolean hovered;
	private int rank;
	private final MouseAdapter interaction = new MouseAdapter()
	{
		@Override public void mouseClicked(MouseEvent event)
		{
			if (SwingUtilities.isRightMouseButton(event))
			{
				showPopup(event);
			}
			else if (event.getClickCount() == 1)
			{
				onExpand.accept(ResultCard.this);
			}
		}
		@Override public void mouseEntered(MouseEvent event) { hovered = true; repaint(); }
		@Override public void mouseExited(MouseEvent event) { hovered = false; repaint(); }
	};

	public ResultCard(Object item, GpPilotClient.Tab tab, GpPilotTheme theme, ItemManager itemManager,
		long cash, boolean unseen, BiConsumer<Integer, Boolean> onAlertFilter, Consumer<ResultCard> onExpand)
	{
		this(item, tab, theme, itemManager, null, cash, unseen, onAlertFilter, null, onExpand);
	}

	public ResultCard(Object item, GpPilotClient.Tab tab, GpPilotTheme theme, ItemManager itemManager,
		ItemIconLoader iconLoader, long cash, boolean unseen, BiConsumer<Integer, Boolean> onAlertFilter,
		Consumer<ResultCard> onExpand)
	{
		this(item, tab, theme, itemManager, iconLoader, cash, unseen, onAlertFilter, null, onExpand);
	}

	public ResultCard(Object item, GpPilotClient.Tab tab, GpPilotTheme theme, ItemManager itemManager,
		ItemIconLoader iconLoader, long cash, boolean unseen, BiConsumer<Integer, Boolean> onAlertFilter,
		BiConsumer<Integer, String> onSearchInGrandExchange, Consumer<ResultCard> onExpand)
	{
		this.theme = theme;
		this.itemManager = itemManager;
		this.iconLoader = iconLoader;
		this.tab = tab;
		this.item = item;
		this.alert = item instanceof AlertItem;
		this.onAlertFilter = onAlertFilter;
		this.onSearchInGrandExchange = onSearchInGrandExchange;
		this.onExpand = onExpand;
		this.cash = cash;
		this.unseen = unseen;
		setLayout(new BorderLayout(6, 0));
		setOpaque(false);
		setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		setBorder(BorderFactory.createEmptyBorder(theme.CARD_PADDING, theme.CARD_PADDING,
			theme.CARD_PADDING, theme.CARD_PADDING));
		setPreferredSize(new Dimension(0, theme.CARD_HEIGHT));
		setMinimumSize(new Dimension(0, theme.CARD_HEIGHT));
		setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
		icon.setPreferredSize(new Dimension(theme.ICON_SIZE, theme.ICON_SIZE));
		icon.setHorizontalAlignment(JLabel.CENTER);
		icon.setOpaque(false);
		iconWell = new JPanel(new BorderLayout())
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
					if (rank > 0 && rank <= 3)
					{
						g.setColor(theme.ACCENT);
						g.fillRoundRect(0, 0, 13, 13, 4, 4);
						g.setColor(theme.SHADOW);
						g.setFont(theme.smallFont);
						g.drawString(Integer.toString(rank), 4, 10);
					}
				}
				finally { g.dispose(); }
			}
		};
		iconWell.setOpaque(false);
		iconWell.setPreferredSize(new Dimension(theme.ICON_WELL_SIZE, theme.ICON_WELL_SIZE));
		iconWell.add(icon, BorderLayout.CENTER);
		add(iconWell, BorderLayout.WEST);
		add(details, BorderLayout.CENTER);
		details.setOpaque(false);
		render(item);
	}

	public int itemId()
	{
		if (item instanceof FlipItem) return value(((FlipItem) item).id);
		if (item instanceof AlchItem) return value(((AlchItem) item).id);
		if (item instanceof FluxItem) return value(((FluxItem) item).id);
		return item instanceof AlertItem ? value(((AlertItem) item).id) : -1;
	}

	public void update(Object updated, long updatedCash, boolean unseen)
	{
		item = updated;
		cash = updatedCash;
		this.unseen = unseen;
		render(updated);
	}

	public void setRank(int value)
	{
		rank = value;
		iconWell.repaint();
	}

	public void setExpanded(boolean value)
	{
		expanded = value;
		render(item);
	}

	private void render(Object value)
	{
		if (value == null)
		{
			return;
		}
		icon.setIcon(null);
		icon.setText("");
		int id = itemId();
		String iconUrl = itemIconUrl();
		if (id > 0)
		{
			AsyncBufferedImage image = itemManager == null ? null : itemManager.getImage(id);
			if (image != null)
			{
				image.addTo(icon);
			}
			else if (iconLoader != null)
			{
				iconLoader.load(id, iconUrl, downloaded -> {
					if (itemId() == id && Objects.equals(itemIconUrl(), iconUrl))
					{
						icon.setIcon(new ImageIcon(downloaded));
						icon.revalidate();
						icon.repaint();
					}
				});
			}
		}
		String itemName = itemName();
		name.setFullText(itemName);
		name.setToolTipText(itemName);
		name.setFont(theme.titleFont);
		name.setForeground(theme.PRIMARY);
		name.setOpaque(false);
		mainValue.setText(valueText());
		mainValue.setFont(theme.profitFont);
		mainValue.setForeground(valueColor());
		mainValue.setToolTipText(valueExactTooltip());
		JPanel heading = new JPanel(new BorderLayout(4, 0));
		heading.setOpaque(false);
		heading.add(name, BorderLayout.CENTER);
		heading.add(mainValue, BorderLayout.EAST);

		JPanel market = marketPanel();
		JPanel meta = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		meta.setOpaque(false);
		JLabel metaLabel = new JLabel(metaLine());
		metaLabel.setFont(theme.smallFont);
		metaLabel.setForeground(theme.SECONDARY);
		metaLabel.setToolTipText("Buy limit: " + Format.exactNumber(limit()) + "; observed 24h volume: " + Format.exactNumber(volume()));
		meta.add(metaLabel);
		Integer confidence = confidence();
		if (confidence != null) meta.add(new ConfidenceBar(confidence, theme));
		String signal = signal();
		if ("dump".equalsIgnoreCase(signal)) meta.add(new Badge("DUMP", theme.DUMP_TEXT, theme.DUMP_PUMP_BG, theme));
		if ("pump".equalsIgnoreCase(signal)) meta.add(new Badge("PUMP", theme.PUMP_TEXT, theme.PUMP_BG, theme));
		if (item instanceof AlertItem && "alch".equalsIgnoreCase(((AlertItem) item).type))
			meta.add(new Badge("HIGH ALCH", theme.ALCH_TEXT, theme.ALCH_BG, theme));
		if (Boolean.FALSE.equals(membersValue())) meta.add(new Badge("F2P", theme.F2P_TEXT, theme.F2P_BG, theme));

		details.removeAll();
		JPanel rows = new JPanel();
		rows.setOpaque(false);
		rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
		rows.add(heading);
		rows.add(market);
		rows.add(meta);
		Dimension metaPreferred = meta.getPreferredSize();
		int cardWidth = getWidth() > 0 ? getWidth() : GpPilotTheme.PANEL_WIDTH;
		Insets cardInsets = getInsets();
		int availableMetaWidth = cardWidth - cardInsets.left - cardInsets.right
			- iconWell.getPreferredSize().width - 6;
		meta.setPreferredSize(new Dimension(metaPreferred.width,
			wrappedFlowHeight(meta, availableMetaWidth)));
		details.add(rows, BorderLayout.NORTH);
		if (alert && ((AlertItem) item).reason != null)
		{
			JPanel alertLine = new JPanel(new BorderLayout(4, 0));
			alertLine.setOpaque(false);
			EllipsisLabel reason = new EllipsisLabel();
			reason.setFullText(((AlertItem) item).reason);
			reason.setToolTipText(((AlertItem) item).reason);
			reason.setFont(theme.smallFont.deriveFont(java.awt.Font.ITALIC));
			reason.setForeground(theme.SECONDARY);
			JLabel time = new JLabel(Format.relativeTime(receivedAt));
			time.setFont(theme.smallFont);
			time.setForeground(theme.SECONDARY);
			alertLine.add(reason, BorderLayout.CENTER);
			alertLine.add(time, BorderLayout.EAST);
			details.add(alertLine, BorderLayout.CENTER);
		}
		if (expanded)
		{
			details.add(expandedDetails(), BorderLayout.SOUTH);
		}
		Insets padding = getInsets();
		int height = Math.max(theme.CARD_HEIGHT + (alert ? 16 : 0),
			details.getPreferredSize().height + padding.top + padding.bottom);
		if (expanded)
		{
			height = Math.max(height, details.getPreferredSize().height + padding.top + padding.bottom);
		}
		setPreferredSize(new Dimension(0, height));
		setMinimumSize(new Dimension(0, height));
		setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
		installHandlers(this);
		revalidate();
		repaint();
	}

	private static int wrappedFlowHeight(JPanel panel, int availableWidth)
	{
		FlowLayout layout = (FlowLayout) panel.getLayout();
		Insets insets = panel.getInsets();
		int lineLimit = Math.max(1, availableWidth - insets.left - insets.right - 2 * layout.getHgap());
		int lineWidth = 0;
		int lineHeight = 0;
		int height = insets.top + insets.bottom + 2 * layout.getVgap();
		int lines = 0;
		for (Component child : panel.getComponents())
		{
			if (!child.isVisible()) continue;
			Dimension preferred = child.getPreferredSize();
			int nextWidth = preferred.width + (lineWidth == 0 ? 0 : layout.getHgap());
			if (lineWidth > 0 && lineWidth + nextWidth > lineLimit)
			{
				height += lineHeight + (lines == 0 ? 0 : layout.getVgap());
				lines++;
				lineWidth = 0;
				lineHeight = 0;
				nextWidth = preferred.width;
			}
			lineWidth += nextWidth;
			lineHeight = Math.max(lineHeight, preferred.height);
		}
		if (lineHeight > 0)
		{
			height += lineHeight + (lines == 0 ? 0 : layout.getVgap());
		}
		return Math.max(panel.getPreferredSize().height, height);
	}

	private JPanel expandedDetails()
	{
		JPanel panel = new JPanel(new BorderLayout(0, 4));
		panel.setOpaque(false);
		JPanel facts = new JPanel(new GridLayout(0, 2, 4, 2));
		facts.setOpaque(false);
		for (String[] fact : facts())
		{
			JLabel key = new JLabel(fact[0]);
			JLabel value = new JLabel(fact[1]);
			key.setFont(theme.smallFont);
			key.setForeground(theme.SECONDARY);
			value.setFont(theme.smallFont);
			value.setForeground(theme.PRIMARY);
			facts.add(key);
			facts.add(value);
		}
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		buttons.setOpaque(false);
		JButton search = new JButton("Search on Grand Exchange");
		search.setFont(theme.smallFont);
		search.setEnabled(onSearchInGrandExchange != null && itemId() > 0);
		search.addActionListener(event -> searchOnGrandExchange());
		JButton wiki = new JButton("OSRS Wiki");
		wiki.setFont(theme.smallFont);
		wiki.addActionListener(event -> LinkBrowser.browse("https://oldschool.runescape.wiki/w/Special:Lookup?type=item&id=" + itemId()));
		buttons.add(search);
		buttons.add(wiki);
		panel.add(facts, BorderLayout.CENTER);
		panel.add(buttons, BorderLayout.SOUTH);
		return panel;
	}

	private List<String[]> facts()
	{
		List<String[]> values = new ArrayList<>();
		if (item instanceof FlipItem)
		{
			FlipItem i = (FlipItem) item;
			fact(values, "Margin", i.margin, " gp");
			fact(values, "GE tax", i.geTax, " gp");
			fact(values, "Net profit", i.netProfit, " gp");
			fact(values, "ROI", i.roiPercent, "%");
			fact(values, "Buy limit", i.buyLimit4h, "");
			fact(values, "Affordable quantity", i.affordableQuantity, "");
			fact(values, "Profit per limit", i.profitPerLimit, " gp");
			fact(values, "Budgeted profit", i.budgetedProfit, " gp");
			fact(values, "24h volume", i.volume24h, "");
			fact(values, "5m volume", i.volume5m, "");
			fact(values, "Volume pressure", i.volumePressure, "%");
			fact(values, "Momentum", i.momentumPercent, "%");
			if (i.lastTrade != null) values.add(new String[]{"Last trade", Format.relativeTimeSeconds(i.lastTrade)});
		}
		else if (item instanceof AlchItem)
		{
			AlchItem i = (AlchItem) item;
			fact(values, "Alch value", i.alchValue, " gp");
			fact(values, "Total cost", i.totalCost, " gp");
			fact(values, "Profit per alch", i.profitPerAlch, " gp");
			fact(values, "ROI", i.roiPercent, "%");
			fact(values, "Hourly estimate", i.hourlyProfitEstimate, " gp");
			fact(values, "Profit per limit", i.profitPerLimit, " gp");
			fact(values, "Affordable quantity", i.affordableQuantity, "");
		}
		else if (item instanceof FluxItem)
		{
			FluxItem i = (FluxItem) item;
			fact(values, "Instant buy", i.instantBuyPrice, " gp");
			fact(values, "Instant sell", i.instantSellPrice, " gp");
			fact(values, "5m buy average", i.averageBuyPrice5m, " gp");
			fact(values, "5m sell average", i.averageSellPrice5m, " gp");
			fact(values, "24h buy average", i.averageBuyPrice24h, " gp");
			fact(values, "24h sell average", i.averageSellPrice24h, " gp");
			fact(values, "Change", i.priceChangePercent, "%");
			fact(values, "Volume spike", i.volumeSpike, "×");
			fact(values, "5m volume", i.volume5m, "");
			fact(values, "Buy limit", i.buyLimit4h, "");
		}
		else if (item instanceof AlertItem)
		{
			AlertItem i = (AlertItem) item;
			fact(values, "Buy limit", i.buyLimit4h, "");
			fact(values, "Affordable quantity", i.affordableQuantity, "");
			fact(values, "Budgeted profit", i.budgetedProfit, " gp");
			fact(values, "24h volume", i.volume24h, "");
		}
		return values;
	}

	private void showPopup(MouseEvent event)
	{
		JPopupMenu popup = new JPopupMenu();
		addMenu(popup, "Open on GpPilot", () -> LinkBrowser.browse(GpPilotClient.resolveItemUrl(itemPath())));
		addMenu(popup, "Open on OSRS Wiki", () -> LinkBrowser.browse("https://oldschool.runescape.wiki/w/Special:Lookup?type=item&id=" + itemId()));
		if (itemId() > 0 && onSearchInGrandExchange != null)
		{
			addMenu(popup, "Search on Grand Exchange", this::searchOnGrandExchange);
		}
		if (onAlertFilter != null)
		{
			addMenu(popup, "Exclude from alerts", () -> onAlertFilter.accept(itemId(), false));
			addMenu(popup, "Only alert me for this item", () -> onAlertFilter.accept(itemId(), true));
		}
		java.awt.Point point = SwingUtilities.convertPoint((Component) event.getSource(), event.getPoint(), this);
		popup.show(this, point.x, point.y);
	}

	private static void addMenu(JPopupMenu popup, String title, Runnable action)
	{
		JMenuItem item = new JMenuItem(title);
		item.addActionListener(event -> action.run());
		popup.add(item);
	}

	void searchOnGrandExchange()
	{
		if (onSearchInGrandExchange != null && itemId() > 0)
		{
			onSearchInGrandExchange.accept(itemId(), itemName());
		}
	}

	private JPanel marketPanel()
	{
		JPanel market = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		market.setOpaque(false);
		JLabel prices = new JLabel(marketLine());
		prices.setFont(theme.bodyFont);
		prices.setForeground(theme.SECONDARY);
		prices.setToolTipText("Buy: " + Format.exactGp(buyPrice()) + "; sell: " + Format.exactGp(sellPrice()));
		market.add(prices);
		if (roi() != null)
		{
			JLabel roi = new JLabel(Format.percent(roi()));
			roi.setFont(theme.smallFont);
			roi.setForeground(roi() < 0 ? theme.LOSS : theme.PROFIT);
			roi.setOpaque(true);
			roi.setBackground(roi() < 0 ? theme.LOSS_BACKGROUND : theme.PROFIT_BACKGROUND);
			roi.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(
				roi() < 0 ? theme.LOSS_BORDER : theme.PROFIT_BORDER),
				BorderFactory.createEmptyBorder(0, 3, 0, 3)));
			market.add(roi);
		}
		return market;
	}

	private String marketLine()
	{
		if (item instanceof FlipItem || item instanceof AlertItem)
		{
			return "Buy " + Format.shortNumber(buyPrice()) + " → Sell " + Format.shortNumber(sellPrice());
		}
		if (item instanceof AlchItem)
		{
			return "Buy " + Format.shortNumber(buyPrice()) + " · Alch " + Format.shortNumber(((AlchItem) item).alchValue);
		}
		return "Buy " + Format.shortNumber(((FluxItem) item).instantBuyPrice) + " · Sell "
			+ Format.shortNumber(((FluxItem) item).instantSellPrice);
	}

	private String metaLine()
	{
		return "Limit " + Format.shortNumber(limit()) + " · Vol " + Format.shortNumber(volume());
	}

	private String valueText()
	{
		if (item instanceof FlipItem)
		{
			FlipItem i = (FlipItem) item;
			Long p = cash > 0 && i.budgetedProfit != null ? i.budgetedProfit : i.netProfit;
			return Format.signedProfit(p) + (cash > 0 && i.budgetedProfit != null ? " total" : "");
		}

		if (item instanceof AlchItem) return Format.signedProfit(((AlchItem) item).profitPerAlch);
		if (item instanceof FluxItem)
		{
			Double change = ((FluxItem) item).priceChangePercent;
			return change == null ? "—" : (change >= 0 ? "▲ " : "▼ ") + Format.percent(Math.abs(change));
		}
		AlertItem i = (AlertItem) item;
		return Format.signedProfit(i.budgetedProfit != null ? i.budgetedProfit : i.netProfit);
	}

	private String valueExactTooltip()
	{
		if (item instanceof FlipItem)
		{
			FlipItem i = (FlipItem) item;
			Number value = cash > 0 && i.budgetedProfit != null ? i.budgetedProfit : i.netProfit;
			return Format.exactGp(value) + (cash > 0 && i.budgetedProfit != null ? " total" : "");
		}
		if (item instanceof AlchItem) return Format.exactGp(((AlchItem) item).profitPerAlch);
		if (item instanceof FluxItem) return Format.percent(((FluxItem) item).priceChangePercent);
		AlertItem i = (AlertItem) item;
		return Format.exactGp(i.budgetedProfit != null ? i.budgetedProfit : i.netProfit);
	}

	private java.awt.Color valueColor()
	{
		Number n;
		if (item instanceof FlipItem) n = ((FlipItem) item).netProfit;
		else if (item instanceof AlchItem) n = ((AlchItem) item).profitPerAlch;
		else if (item instanceof AlertItem) n = ((AlertItem) item).netProfit;
		else n = ((FluxItem) item).priceChangePercent;
		return n == null ? theme.SECONDARY : n.doubleValue() < 0 ? theme.LOSS : theme.PROFIT;
	}

	private String itemName()
	{
		if (item instanceof FlipItem) return safe(((FlipItem) item).name);
		if (item instanceof AlchItem) return safe(((AlchItem) item).name);
		if (item instanceof FluxItem) return safe(((FluxItem) item).name);
		return safe(((AlertItem) item).name);
	}

	private String itemPath()
	{
		if (item instanceof FlipItem) return ((FlipItem) item).itemPath;
		if (item instanceof AlchItem) return ((AlchItem) item).itemPath;
		if (item instanceof FluxItem) return ((FluxItem) item).itemPath;
		return ((AlertItem) item).itemPath;
	}

	private String itemIconUrl()
	{
		if (item instanceof FlipItem) return ((FlipItem) item).iconUrl;
		if (item instanceof AlchItem) return ((AlchItem) item).iconUrl;
		if (item instanceof FluxItem) return ((FluxItem) item).iconUrl;
		return item instanceof AlertItem ? ((AlertItem) item).iconUrl : null;
	}

	private String signal()
	{
		if (item instanceof FlipItem) return ((FlipItem) item).signal;
		if (item instanceof FluxItem) return ((FluxItem) item).signal;
		return item instanceof AlertItem ? ((AlertItem) item).signal : null;
	}

	private boolean members()
	{
		return Boolean.TRUE.equals(membersValue());
	}

	private Boolean membersValue()
	{
		return item instanceof FlipItem ? ((FlipItem) item).members
			: item instanceof AlchItem ? ((AlchItem) item).members
			: item instanceof FluxItem ? ((FluxItem) item).members : ((AlertItem) item).members;
	}

	private Integer confidence()
	{
		return item instanceof FlipItem ? ((FlipItem) item).confidence
			: item instanceof FluxItem ? ((FluxItem) item).confidence
			: item instanceof AlertItem ? ((AlertItem) item).confidence : null;
	}

	private Double roi()
	{
		return item instanceof FlipItem ? ((FlipItem) item).roiPercent
			: item instanceof AlchItem ? ((AlchItem) item).roiPercent
			: item instanceof AlertItem ? ((AlertItem) item).roiPercent : null;
	}

	private Long buyPrice()
	{
		return item instanceof FlipItem ? ((FlipItem) item).buyPrice
			: item instanceof AlchItem ? ((AlchItem) item).buyPrice
			: item instanceof AlertItem ? ((AlertItem) item).buyPrice : null;
	}

	private Long sellPrice()
	{
		return item instanceof FlipItem ? ((FlipItem) item).sellPrice
			: item instanceof AlertItem ? ((AlertItem) item).sellPrice : null;
	}

	private Long limit()
	{
		return item instanceof FlipItem ? ((FlipItem) item).buyLimit4h
			: item instanceof AlchItem ? ((AlchItem) item).buyLimit4h
			: item instanceof FluxItem ? ((FluxItem) item).buyLimit4h
			: item instanceof AlertItem ? ((AlertItem) item).buyLimit4h : null;
	}

	private Long volume()
	{
		return item instanceof FlipItem ? ((FlipItem) item).volume24h
			: item instanceof AlchItem ? ((AlchItem) item).volume24h
			: item instanceof FluxItem ? ((FluxItem) item).volume24h
			: ((AlertItem) item).volume24h;
	}

	private static void fact(List<String[]> values, String name, Number value, String unit)
	{
		if (value == null) return;
		String formatted = "%".equals(unit) ? Format.percent(value)
			: "×".equals(unit) ? Format.spike(value) : Format.exactNumber(value) + unit;
		values.add(new String[]{name, formatted});
	}

	private static int value(Integer value) { return value == null ? -1 : value; }
	private static String safe(String value) { return value == null ? "Unknown item" : value; }
	private void installHandlers(Component component)
	{
		component.removeMouseListener(interaction);
		if (!(component instanceof JButton))
		{
			component.addMouseListener(interaction);
		}
		if (component instanceof java.awt.Container)
		{
			for (Component child : ((java.awt.Container) component).getComponents())
			{
				installHandlers(child);
			}
		}
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(hovered ? theme.HOVER : theme.CARD);
			g.fillRoundRect(0, 0, getWidth(), getHeight(), theme.CARD_RADIUS, theme.CARD_RADIUS);
			g.setColor(expanded ? theme.EXPANDED_BORDER : hovered ? theme.HOVER_BORDER : theme.BORDER);
			g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
				theme.CARD_RADIUS, theme.CARD_RADIUS);
			if (unseen)
			{
				g.setColor(theme.ACCENT);
				g.fillRoundRect(0, 0, 5, getHeight(), 10, 10);
				g.fillRect(2, 0, 3, getHeight());
			}
		}
		finally { g.dispose(); }
		super.paintComponent(graphics);
	}

	private static final class EllipsisLabel extends JLabel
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
			String display = fullText;
			int available = Math.max(0, getWidth() - getInsets().left - getInsets().right);
			java.awt.FontMetrics metrics = graphics.getFontMetrics(getFont());
			while (!display.isEmpty() && metrics.stringWidth(display) > available)
			{
				display = display.substring(0, display.length() - 1);
			}
			if (!display.equals(fullText)) display = display.isEmpty() ? "…" : display + "…";
			if (!display.equals(getText())) setText(display);
			Graphics2D g = (Graphics2D) graphics.create();
			try
			{
				g.setFont(getFont());
				g.setColor(GpPilotTheme.SHADOW);
				java.awt.FontMetrics fm = g.getFontMetrics();
				g.drawString(display, getInsets().left + 1,
					(getHeight() - fm.getHeight()) / 2 + fm.getAscent() + 1);
			}
			finally { g.dispose(); }
			super.paintComponent(graphics);
		}
	}

	private static final class ShadowLabel extends JLabel
	{
		private ShadowLabel()
		{
			setHorizontalAlignment(JLabel.RIGHT);
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = (Graphics2D) graphics.create();
			try
			{
				g.setFont(getFont());
				g.setColor(GpPilotTheme.SHADOW);
				java.awt.FontMetrics fm = g.getFontMetrics();
				int x = getInsets().left + Math.max(0, getWidth() - getInsets().right
					- fm.stringWidth(getText()));
				g.drawString(getText(), x + 1, (getHeight() - fm.getHeight()) / 2 + fm.getAscent() + 1);
			}
			finally { g.dispose(); }
			super.paintComponent(graphics);
		}
	}
}
