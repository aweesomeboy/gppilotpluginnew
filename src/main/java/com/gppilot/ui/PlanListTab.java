package com.gppilot.ui;

import com.gppilot.api.dto.TimeArbitrageResponse;
import com.gppilot.util.Format;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;

public final class PlanListTab extends JPanel
{
	private final GpPilotTheme theme;
	private final JPanel bannerSlot = new JPanel();
	private final JPanel list = new JPanel();
	private final JLabel summary = new JLabel("Public arbitrage opportunities");
	private final List<TimeArbitrageResponse.Opportunity> opportunities = new ArrayList<>();
	private final Consumer<TimeArbitrageResponse.Opportunity> onPilotChange;
	private Integer activePlanId;
	private Integer expandedPlanId;
	private boolean loading;

	public PlanListTab(GpPilotTheme theme, ItemManager itemManager,
		Consumer<TimeArbitrageResponse.Opportunity> onPilotChange)
	{
		super(new BorderLayout(0, GpPilotTheme.SMALL_GAP));
		this.theme = theme;
		this.onPilotChange = onPilotChange;
		setOpaque(false);
		bannerSlot.setOpaque(false);
		summary.setFont(theme.smallFont);
		summary.setForeground(theme.SECONDARY);
		summary.setBorder(BorderFactory.createEmptyBorder(2, 2, 3, 2));
		list.setOpaque(false);
		list.setLayout(new javax.swing.BoxLayout(list, javax.swing.BoxLayout.Y_AXIS));
		JScrollPane scroll = new JScrollPane(list);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.setOpaque(false);
		scroll.getViewport().setOpaque(false);
		scroll.getVerticalScrollBar().setUnitIncrement(18);
		add(bannerSlot, BorderLayout.NORTH);
		add(scroll, BorderLayout.CENTER);
		render(itemManager);
	}

	public boolean isPilotActive()
	{
		return activePlanId != null;
	}

	public void setLoading(boolean loading, ItemManager itemManager)
	{
		this.loading = loading;
		if (loading && opportunities.isEmpty())
		{
			summary.setText("Loading public arbitrage opportunities…");
		}
		else if (!loading && opportunities.isEmpty())
		{
			summary.setText("Public arbitrage opportunities");
		}
		render(itemManager);
	}

	public void setResponse(TimeArbitrageResponse response, boolean stale, ItemManager itemManager,
		Runnable retry)
	{
		if (response == null || response.items == null)
		{
			setError("The arbitrage feed returned an incomplete response",
				Collections.emptyList(), itemManager, retry);
			return;
		}
		opportunities.clear();
		loading = false;
		for (TimeArbitrageResponse.Opportunity opportunity : response.items)
		{
			if (opportunity != null && opportunity.id != null && opportunity.id > 0
				&& opportunity.name != null && !opportunity.name.trim().isEmpty())
			{
				opportunities.add(opportunity);
			}
		}
		summary.setText(opportunities.size() + " public opportunities · historical estimates");
		if (expandedPlanId != null && find(expandedPlanId) == null)
		{
			expandedPlanId = null;
		}
		bannerSlot.removeAll();
		if (stale || Boolean.TRUE.equals(response.stale))
		{
			bannerSlot.add(new StateBanner("Arbitrage data may be stale",
				Collections.singletonList("Historical results are not guaranteed fills or earnings"),
				true, retry, theme));
		}
		if (activePlanId != null)
		{
			TimeArbitrageResponse.Opportunity refreshed = find(activePlanId);
			if (refreshed == null)
			{
				activePlanId = null;
				onPilotChange.accept(null);
			}
			else
			{
				onPilotChange.accept(refreshed);
			}
		}
		render(itemManager);
	}

	public void setError(String title, List<String> details, ItemManager itemManager, Runnable retry)
	{
		loading = false;
		bannerSlot.removeAll();
		bannerSlot.add(new StateBanner(title, details, false, retry, theme));
		if (opportunities.isEmpty())
		{
			summary.setText("No opportunities available");
		}
		render(itemManager);
	}

	public int getOpportunityCount()
	{
		return opportunities.size();
	}

	public TimeArbitrageResponse.Opportunity getTopOpportunity()
	{
		return opportunities.isEmpty() ? null : opportunities.get(0);
	}

	public void clearPilot()
	{
		if (activePlanId != null)
		{
			activePlanId = null;
			onPilotChange.accept(null);
		}
	}

	private void togglePilot(TimeArbitrageResponse.Opportunity opportunity, ItemManager itemManager)
	{
		if (activePlanId != null && activePlanId.equals(opportunity.id))
		{
			activePlanId = null;
			onPilotChange.accept(null);
		}
		else
		{
			activePlanId = opportunity.id;
			onPilotChange.accept(opportunity);
		}
		render(itemManager);
	}

	private TimeArbitrageResponse.Opportunity find(int id)
	{
		for (TimeArbitrageResponse.Opportunity opportunity : opportunities)
		{
			if (opportunity.id == id)
			{
				return opportunity;
			}
		}
		return null;
	}

	private void render(ItemManager itemManager)
	{
		list.removeAll();
		list.add(summary);
		if (opportunities.isEmpty())
		{
			JLabel empty = new JLabel(loading ? "Loading…" : "No public arbitrage opportunities available.",
				SwingConstants.CENTER);
			empty.setFont(theme.smallFont);
			empty.setForeground(theme.SECONDARY);
			empty.setBorder(BorderFactory.createEmptyBorder(12, 4, 12, 4));
			list.add(empty);
		}
		else
		{
			for (TimeArbitrageResponse.Opportunity opportunity : opportunities)
			{
				list.add(new OpportunityCard(opportunity, itemManager));
				list.add(javax.swing.Box.createVerticalStrut(GpPilotTheme.CARD_GAP));
			}
		}
		list.revalidate();
		list.repaint();
	}

	private final class OpportunityCard extends JPanel
	{
		private boolean expanded;

		private OpportunityCard(TimeArbitrageResponse.Opportunity opportunity, ItemManager itemManager)
		{
			super(new BorderLayout(5, 3));
			expanded = expandedPlanId != null && expandedPlanId.equals(opportunity.id);
			setOpaque(true);
			setBackground(theme.CARD);
			setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(
				activePlanId != null && activePlanId.equals(opportunity.id) ? theme.HIGHLIGHT : theme.BORDER),
				BorderFactory.createEmptyBorder(5, 5, 5, 5)));
			setAlignmentX(LEFT_ALIGNMENT);
			setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));

			JPanel heading = new JPanel(new BorderLayout(4, 0));
			heading.setOpaque(false);
			JLabel icon = new JLabel();
			icon.setPreferredSize(new Dimension(32, 32));
			if (itemManager != null)
			{
				AsyncBufferedImage image = itemManager.getImage(opportunity.id);
				if (image != null) image.addTo(icon);
			}
			JLabel name = new JLabel(opportunity.name);
			name.setFont(theme.titleFont);
			name.setForeground(theme.PRIMARY);
			JLabel arrow = new JLabel(expanded ? "−" : "+");
			arrow.setFont(theme.bodyFont);
			arrow.setForeground(theme.ACCENT);
			heading.add(icon, BorderLayout.WEST);
			heading.add(name, BorderLayout.CENTER);
			heading.add(arrow, BorderLayout.EAST);
			heading.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			MouseAdapter expandAction = new MouseAdapter()
			{
				@Override public void mouseClicked(MouseEvent event)
				{
					expanded = !expanded;
					expandedPlanId = expanded ? opportunity.id : null;
					render(itemManager);
				}
			};
			heading.addMouseListener(expandAction);
			icon.addMouseListener(expandAction);
			name.addMouseListener(expandAction);
			arrow.addMouseListener(expandAction);
			add(heading, BorderLayout.NORTH);

			JLabel priceLine = new JLabel("Buy " + gp(opportunity.expectedBuyGp)
				+ "  ·  Sell " + gp(opportunity.expectedSellGp));
			priceLine.setFont(theme.smallFont);
			priceLine.setForeground(theme.BODY);
			add(priceLine, BorderLayout.CENTER);

			if (expanded)
			{
				JPanel details = new JPanel(new BorderLayout(0, 4));
				details.setOpaque(false);
				JPanel facts = new JPanel(new GridLayout(0, 2, 4, 2));
				facts.setOpaque(false);
				addFact(facts, "Historical net", gp(opportunity.avgNetGp));
				addFact(facts, "Average net", percent(opportunity.avgNetPct));
				addFact(facts, "Trades / wins", number(opportunity.trades) + " / " + number(opportunity.wins));
				addFact(facts, "24h volume", number(opportunity.volume24h));
				addFact(facts, "Buy limit", number(opportunity.buyLimit));
				addFact(facts, "Expected net", gp(opportunity.expectedNetGp));
				addFact(facts, "Buy time", planHour(opportunity.buyHour));
				addFact(facts, "Sell time", planHour(opportunity.sellHour));
				details.add(facts, BorderLayout.CENTER);
				JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
				actions.setOpaque(false);
				JButton pilot = new JButton(isPilotActive(opportunity) ? "Stop pilot" : "Pilot");
				pilot.setFont(theme.smallFont);
				pilot.setToolTipText("Press E in the matching Grand Exchange setup to fill the plan price. "
					+ "GpPilot will not submit an offer.");
				pilot.setEnabled(hasUsablePlanPrice(opportunity));
				pilot.addActionListener(event -> togglePilot(opportunity, itemManager));
				actions.add(pilot);
				details.add(actions, BorderLayout.SOUTH);
				add(details, BorderLayout.SOUTH);
			}
		}

		private boolean isPilotActive(TimeArbitrageResponse.Opportunity opportunity)
		{
			return activePlanId != null && activePlanId.equals(opportunity.id);
		}

		private boolean hasUsablePlanPrice(TimeArbitrageResponse.Opportunity opportunity)
		{
			return positive(opportunity.expectedBuyGp) || positive(opportunity.expectedSellGp);
		}
	}

	private void addFact(JPanel facts, String label, String value)
	{
		JLabel key = new JLabel(label);
		key.setFont(theme.smallFont);
		key.setForeground(theme.SECONDARY);
		JLabel content = new JLabel(value);
		content.setFont(theme.smallFont);
		content.setForeground(theme.PRIMARY);
		facts.add(key);
		facts.add(content);
	}

	private static boolean positive(Long value)
	{
		return value != null && value > 0;
	}

	private static String gp(Long value)
	{
		return value == null || value <= 0 ? "—" : Format.exactGp(value);
	}

	private static String number(Number value)
	{
		return value == null ? "—" : Format.exactNumber(value.longValue());
	}

	private static String planHour(Integer hour)
	{
		if (hour == null || hour < 0 || hour > 23)
		{
			return "—";
		}
		return String.format(java.util.Locale.ROOT, "%02d:00 UTC", hour);
	}

	private static String percent(Double value)
	{
		return value == null ? "—" : Format.percent(value);
	}
}
