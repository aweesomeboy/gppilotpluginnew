package com.gppilot.ui;

import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.AlertItem;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import net.runelite.client.game.ItemManager;

public final class ResultList extends JPanel
{
	private static final int LOAD_MORE_THRESHOLD = 48;
	private final GpPilotTheme theme;
	private final ItemManager itemManager;
	private final ItemIconLoader iconLoader;
	private final GpPilotClient.Tab tab;
	private final JPanel cards = new JPanel();
	private final JScrollPane scrollPane;
	private final JButton loadMore = new JButton("Load more");
	private final Map<Integer, ResultCard> cardById = new HashMap<>();
	private final Set<String> unseenKeys = new HashSet<>();
	private final BiConsumer<Integer, Boolean> onAlertFilter;
	private final BiConsumer<Integer, String> onSearchInGrandExchange;
	private Runnable loadMoreAction = () -> { };
	private ResultCard expanded;
	private long cash;
	private boolean hasMore;
	private boolean loading;
	private boolean loadMorePending;

	public ResultList(GpPilotClient.Tab tab, GpPilotTheme theme, ItemManager itemManager,
		BiConsumer<Integer, Boolean> onAlertFilter)
	{
		this(tab, theme, itemManager, null, onAlertFilter, null);
	}

	public ResultList(GpPilotClient.Tab tab, GpPilotTheme theme, ItemManager itemManager,
		ItemIconLoader iconLoader, BiConsumer<Integer, Boolean> onAlertFilter)
	{
		this(tab, theme, itemManager, iconLoader, onAlertFilter, null);
	}

	public ResultList(GpPilotClient.Tab tab, GpPilotTheme theme, ItemManager itemManager,
		ItemIconLoader iconLoader, BiConsumer<Integer, Boolean> onAlertFilter,
		BiConsumer<Integer, String> onSearchInGrandExchange)
	{
		super(new BorderLayout());
		this.tab = tab;
		this.theme = theme;
		this.itemManager = itemManager;
		this.iconLoader = iconLoader;
		this.onAlertFilter = onAlertFilter;
		this.onSearchInGrandExchange = onSearchInGrandExchange;
		setOpaque(false);
		cards.setLayout(new BoxLayout(cards, BoxLayout.Y_AXIS));
		cards.setOpaque(false);
		scrollPane = new JScrollPane(cards, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
			ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scrollPane.setBorder(null);
		scrollPane.getVerticalScrollBar().setUnitIncrement(16);
		scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scrollPane.getVerticalScrollBar().addAdjustmentListener(event -> loadMoreAtBottom());
		add(scrollPane, BorderLayout.CENTER);
		loadMore.setFont(theme.bodyFont);
		loadMore.setForeground(theme.ACCENT);
		loadMore.setVisible(false);
		loadMore.addActionListener(event -> requestLoadMore());
		add(loadMore, BorderLayout.SOUTH);
	}

	public void render(List<?> items, long cash, Set<String> unseen, boolean append, boolean hasMore)
	{
		this.cash = cash;
		this.hasMore = hasMore;
		if (!append)
		{
			cards.setLayout(new BoxLayout(cards, BoxLayout.Y_AXIS));
			cards.setPreferredSize(null);
		}
		if (!append)
		{
			unseenKeys.clear();
			if (unseen != null) unseenKeys.addAll(unseen);
		}
		int oldScroll = scrollPane.getVerticalScrollBar().getValue();
		Integer expandedId = expanded == null ? null : expanded.itemId();
		if (!append)
		{
			cards.removeAll();
			expanded = null;
			Set<Integer> retained = new HashSet<>();
			for (Object item : items)
			{
				int id = itemId(item);
				if (id >= 0) retained.add(id);
			}
			cardById.keySet().retainAll(retained);
		}
		if (items != null)
		{
			int rank = 0;
			for (Object item : items)
			{
				int id = itemId(item);
				if (id < 0) continue;
				rank++;
				ResultCard card = cardById.get(id);
				if (card == null)
				{
					card = new ResultCard(item, tab, theme, itemManager, iconLoader, cash, isUnseen(item),
						onAlertFilter, onSearchInGrandExchange, this::toggleExpanded);
					cardById.put(id, card);
				}
				else
				{
					card.update(item, cash, isUnseen(item));
				}
				card.setRank(rank <= 3 ? rank : 0);
				if (expandedId != null && id == expandedId)
				{
					expanded = card;
					card.setExpanded(true);
				}
				cards.add(card);
				cards.add(Box.createRigidArea(new Dimension(0, theme.CARD_GAP)));
			}
		}
		loadMore.setVisible(hasMore);
		cards.revalidate();
		cards.repaint();
		SwingUtilities.invokeLater(() -> scrollPane.getVerticalScrollBar().setValue(oldScroll));
	}

	public void setLoadMoreAction(Runnable action)
	{
		loadMoreAction = action;
	}

	public void setLoading(boolean loading)
	{
		this.loading = loading;
		loadMore.setEnabled(!loading);
		if (!loading) loadMorePending = false;
	}

	public void showSkeletons()
	{
		hasMore = false;
		loadMorePending = false;
		cards.setLayout(new BoxLayout(cards, BoxLayout.Y_AXIS));
		cards.setPreferredSize(null);
		cards.removeAll();
		cardById.clear();
		expanded = null;
		for (int i = 0; i < 6; i++)
		{
			cards.add(new SkeletonCard(theme));
			if (i < 5) cards.add(Box.createRigidArea(new Dimension(0, theme.CARD_GAP)));
		}
		loadMore.setVisible(false);
		scrollPane.getVerticalScrollBar().setValue(0);
		revalidate();
		repaint();
	}

	public void showEmpty(String title, String message, Runnable reset)
	{
		showNotice(title, message, "Reset filters", reset);
	}

	public void showNotice(String title, String message, String actionText, Runnable action)
	{
		hasMore = false;
		cards.removeAll();
		cardById.clear();
		expanded = null;
		cards.setLayout(new GridBagLayout());
		JPanel empty = new JPanel(new BorderLayout(0, 6));
		empty.setOpaque(false);
		javax.swing.JLabel heading = new javax.swing.JLabel(title, javax.swing.SwingConstants.CENTER);
		heading.setFont(theme.titleFont);
		heading.setForeground(theme.PRIMARY);
		javax.swing.JLabel detail = new javax.swing.JLabel(message, javax.swing.SwingConstants.CENTER);
		detail.setFont(theme.smallFont);
		detail.setForeground(theme.SECONDARY);
		JButton button = new JButton(actionText);
		button.addActionListener(event -> action.run());
		empty.add(heading, BorderLayout.NORTH);
		empty.add(detail, BorderLayout.CENTER);
		empty.add(button, BorderLayout.SOUTH);
		empty.setPreferredSize(new Dimension(200, 150));
		GridBagConstraints constraints = new GridBagConstraints();
		constraints.gridx = 0;
		constraints.gridy = 0;
		constraints.weightx = 1;
		constraints.weighty = 1;
		constraints.anchor = GridBagConstraints.CENTER;
		constraints.fill = GridBagConstraints.NONE;
		cards.add(empty, constraints);
		cards.setPreferredSize(new Dimension(200, 400));
		loadMore.setVisible(false);
		revalidate();
		repaint();
	}

	public JScrollPane getScrollPane()
	{
		return scrollPane;
	}

	private void loadMoreAtBottom()
	{
		javax.swing.JScrollBar scrollbar = scrollPane.getVerticalScrollBar();
		int bottom = scrollbar.getMaximum() - scrollbar.getVisibleAmount();
		if (bottom > 0 && bottom - scrollbar.getValue() <= LOAD_MORE_THRESHOLD)
		{
			requestLoadMore();
		}
	}

	private void requestLoadMore()
	{
		if (!hasMore || loading || loadMorePending)
		{
			return;
		}
		loadMorePending = true;
		loadMoreAction.run();
		SwingUtilities.invokeLater(() -> {
			if (!loading) loadMorePending = false;
		});
	}

	private void toggleExpanded(ResultCard card)
	{
		if (expanded != null && expanded != card) expanded.setExpanded(false);
		if (expanded == card)
		{
			card.setExpanded(false);
			expanded = null;
		}
		else
		{
			expanded = card;
			card.setExpanded(true);
		}
	}

	private boolean isUnseen(Object item)
	{
		return item instanceof AlertItem && unseenKeys.contains(((AlertItem) item).alertKey);
	}

	private static int itemId(Object item)
	{
		if (item instanceof com.gppilot.api.dto.FlipItem) return number(((com.gppilot.api.dto.FlipItem) item).id);
		if (item instanceof com.gppilot.api.dto.AlchItem) return number(((com.gppilot.api.dto.AlchItem) item).id);
		if (item instanceof com.gppilot.api.dto.FluxItem) return number(((com.gppilot.api.dto.FluxItem) item).id);
		return item instanceof AlertItem ? number(((AlertItem) item).id) : -1;
	}

	private static int number(Integer value) { return value == null ? -1 : value; }
}
