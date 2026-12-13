package com.gppilot.ui;

import com.gppilot.slots.SlotTrackerService;
import com.gppilot.util.Format;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;

public final class SlotsTab extends JPanel
{
	private final GpPilotTheme theme;
	private final ItemManager itemManager;
	private final ConfigManager configManager;
	private final JPanel cards = new JPanel();
	private final JScrollPane scrollPane;
	private final JPanel bannerSlot = new JPanel();
	private final JLabel summary = new JLabel("Log in to see your GE offers");
	private final Map<Integer, SlotCard> bySlot = new HashMap<>();
	private final Set<Integer> unseenSlots = new HashSet<>();
	private Set<Integer> previousAttentionSlots = new HashSet<>();
	private Runnable refreshAction = () -> { };
	private int attentionCount;
	private boolean viewed;
	private SlotTrackerService.View currentView;
	private int expandedSlot = -1;

	public SlotsTab(GpPilotTheme theme, ItemManager itemManager, ConfigManager configManager)
	{
		super(new BorderLayout(0, 4));
		this.theme = theme;
		this.itemManager = itemManager;
		this.configManager = configManager;
		setOpaque(false);
		summary.setFont(theme.smallFont);
		summary.setForeground(theme.SECONDARY);
		bannerSlot.setLayout(new javax.swing.BoxLayout(bannerSlot, javax.swing.BoxLayout.Y_AXIS));
		bannerSlot.setOpaque(false);
		cards.setOpaque(false);
		cards.setLayout(new javax.swing.BoxLayout(cards, javax.swing.BoxLayout.Y_AXIS));
		scrollPane = new JScrollPane(cards, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
			ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scrollPane.setBorder(null);
		scrollPane.getVerticalScrollBar().setUnitIncrement(16);
		scrollPane.getHorizontalScrollBar().setEnabled(false);
		JPanel header = new JPanel(new BorderLayout(0, 3));
		header.setOpaque(false);
		header.add(summary, BorderLayout.NORTH);
		header.add(bannerSlot, BorderLayout.CENTER);
		add(header, BorderLayout.NORTH);
		add(scrollPane, BorderLayout.CENTER);
	}

	public void setRefreshAction(Runnable action)
	{
		refreshAction = action == null ? () -> { } : action;
	}

	public void setEnabledTracker(boolean enabled)
	{
		if (!enabled)
		{
			showNotice("GE slot tracker is off", "Enable the tracker to compare your offers with market prices", "Turn on");
		}
		else if (currentView != null)
		{
			update(currentView);
		}
	}

	public void markViewed()
	{
		viewed = true;
		unseenSlots.clear();
		attentionCount = 0;
		previousAttentionSlots = currentAttentionSlots();
	}

	public int getAttentionCount()
	{
		return attentionCount;
	}

	public void update(SlotTrackerService.View view)
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(() -> update(view));
			return;
		}
		currentView = view;
		if (!view.enabled)
		{
			setEnabledTracker(false);
			return;
		}
		if (!view.online && view.slots.stream().noneMatch(slot -> slot.offer != null))
		{
			showNotice("Log in to see your GE offers", "Your offers are read locally and never sent to GpPilot", null);
			return;
		}
		boolean hasOffer = view.slots.stream().anyMatch(slot -> slot.offer != null);
		if (view.online && !hasOffer)
		{
			showNotice("No active offers", "Place an offer in the GE to track it", null);
			return;
		}

		long now = System.currentTimeMillis();
		String freshness = view.priceUpdatedAt <= 0 ? view.failed ? "price data unavailable" : "waiting for prices"
			: "prices " + Format.relativeTime(view.priceUpdatedAt);
		summary.setText(view.active + " active · " + view.attention + " need attention · " + freshness);
		Set<Integer> attentionSlots = new HashSet<>();
		for (SlotTrackerService.SlotDisplay slot : view.slots)
		{
			if (slot.offer != null && slot.status != null && slot.status.needsAttention())
			{
				attentionSlots.add(slot.slot);
			}
		}
		unseenSlots.retainAll(attentionSlots);
		if (!viewed) unseenSlots.addAll(attentionSlots);
		else
		{
			Set<Integer> newlyAttentive = new HashSet<>(attentionSlots);
			newlyAttentive.removeAll(previousAttentionSlots);
			unseenSlots.addAll(newlyAttentive);
		}
		previousAttentionSlots = attentionSlots;
		attentionCount = unseenSlots.size();

		bannerSlot.removeAll();
		if (view.failed)
		{
			bannerSlot.add(new StateBanner("Prices unavailable",
				Collections.singletonList("Your GE offers are still shown"),
				false, refreshAction, theme));
		}

		else if (view.priceUpdatedAt > 0 && now - view.priceUpdatedAt > 10 * 60_000L)
		{
			bannerSlot.add(new StateBanner("Prices are " + Format.relativeTime(view.priceUpdatedAt)
				+ " old · showing last good data", java.util.Collections.emptyList(), true, refreshAction, theme));
		}

		int oldScroll = scrollPane.getVerticalScrollBar().getValue();
		Set<Integer> retained = new HashSet<>();
		cards.removeAll();
		cards.setLayout(new javax.swing.BoxLayout(cards, javax.swing.BoxLayout.Y_AXIS));
		for (SlotTrackerService.SlotDisplay display : view.slots)
		{
			retained.add(display.slot);
			SlotCard card = bySlot.get(display.slot);
			if (card == null)
			{
				final int slot = display.slot;
				card = new SlotCard(display, !view.online, view.failed, view.offlineAt, theme, itemManager,
					() -> toggleExpanded(slot));
				bySlot.put(display.slot, card);
			}
			else
			{
				card.update(display, !view.online, view.failed, view.offlineAt);
			}
			cards.add(card);
			cards.add(javax.swing.Box.createRigidArea(new Dimension(0, GpPilotTheme.CARD_GAP)));
		}
		bySlot.keySet().retainAll(retained);
		cards.revalidate();
		cards.repaint();
		revalidate();
		repaint();
		SwingUtilities.invokeLater(() -> scrollPane.getVerticalScrollBar().setValue(oldScroll));
	}

	private Set<Integer> currentAttentionSlots()
	{
		Set<Integer> slots = new HashSet<>();
		if (currentView != null)
		{
			for (SlotTrackerService.SlotDisplay slot : currentView.slots)
			{
				if (slot.offer != null && slot.status != null && slot.status.needsAttention())
				{
					slots.add(slot.slot);
				}
			}
		}
		return slots;
	}

	private void toggleExpanded(int slot)
	{
		expandedSlot = expandedSlot == slot ? -1 : slot;
		for (Map.Entry<Integer, SlotCard> entry : bySlot.entrySet())
		{
			entry.getValue().setExpanded(entry.getKey() == expandedSlot);
		}
	}

	private void showNotice(String title, String detail, String actionText)
	{
		bannerSlot.removeAll();
		cards.removeAll();
		bySlot.clear();
		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.setOpaque(false);
		JLabel heading = new JLabel(title, JLabel.CENTER);
		heading.setFont(theme.titleFont);
		heading.setForeground(theme.PRIMARY);
		JLabel hint = new JLabel(detail, JLabel.CENTER);
		hint.setFont(theme.smallFont);
		hint.setForeground(theme.SECONDARY);
		content.add(heading, BorderLayout.NORTH);
		content.add(hint, BorderLayout.CENTER);
		if (actionText != null)
		{
			JButton enable = new JButton(actionText);
			enable.setFont(theme.bodyFont);
			enable.addActionListener(event -> configManager.setConfiguration("gppilot", "slotTrackerEnabled", true));
			content.add(enable, BorderLayout.SOUTH);
		}
		content.setPreferredSize(new Dimension(200, 150));
		cards.setLayout(new java.awt.GridBagLayout());
		java.awt.GridBagConstraints constraints = new java.awt.GridBagConstraints();
		constraints.gridx = 0;
		constraints.gridy = 0;
		constraints.weightx = 1;
		constraints.weighty = 1;
		constraints.anchor = java.awt.GridBagConstraints.CENTER;
		cards.add(content, constraints);
		cards.revalidate();
		cards.repaint();
		revalidate();
		repaint();
	}
}
