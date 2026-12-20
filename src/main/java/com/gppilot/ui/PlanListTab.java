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
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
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
	private final JPanel status = new JPanel();
	private final JLabel freshness = new JLabel("Price update time unavailable");
	private final JPanel pilotStatus = new JPanel(new BorderLayout(GpPilotTheme.SMALL_GAP, 0));
	private final JLabel pilotStatusLabel = new JLabel();
	private final JButton stopPilotButton = new JButton("Stop Pilot");
	private final JLabel summary = new JLabel("Public arbitrage opportunities");
	private final List<TimeArbitrageResponse.Opportunity> opportunities = new ArrayList<>();
	private final Consumer<TimeArbitrageResponse.Opportunity> onPilotChange;
	private final Consumer<List<TimeArbitrageResponse.Opportunity>> onPlansUpdated;
	private Integer activePlanId;
	private Integer expandedPlanId;
	private boolean loading;

	public PlanListTab(GpPilotTheme theme, ItemManager itemManager,
		Consumer<TimeArbitrageResponse.Opportunity> onPilotChange,
		Consumer<List<TimeArbitrageResponse.Opportunity>> onPlansUpdated)
	{
		super(new BorderLayout(0, GpPilotTheme.SMALL_GAP));
		this.theme = theme;
		this.onPilotChange = onPilotChange;
		this.onPlansUpdated = onPlansUpdated;
		setOpaque(false);
		bannerSlot.setOpaque(false);
		status.setOpaque(false);
		status.setLayout(new BoxLayout(status, BoxLayout.Y_AXIS));
		freshness.setFont(theme.smallFont);
		freshness.setForeground(theme.SECONDARY);
		freshness.setBorder(BorderFactory.createEmptyBorder(2, 2, 3, 2));
		pilotStatus.setOpaque(true);
		pilotStatus.setBackground(theme.CHIP_ACTIVE);
		pilotStatus.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(theme.HIGHLIGHT),
			BorderFactory.createEmptyBorder(3, 5, 3, 3)));
		pilotStatusLabel.setFont(theme.smallFont);
		pilotStatusLabel.setForeground(theme.HIGHLIGHT);
		stopPilotButton.setFont(theme.smallFont);
		stopPilotButton.setMargin(new java.awt.Insets(1, 4, 1, 4));
		stopPilotButton.addActionListener(event -> {
			clearPilot();
			render(itemManager);
		});
		pilotStatus.add(pilotStatusLabel, BorderLayout.CENTER);
		pilotStatus.add(stopPilotButton, BorderLayout.EAST);
		pilotStatus.setVisible(false);
		status.add(bannerSlot);
		status.add(freshness);
		status.add(pilotStatus);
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
		add(status, BorderLayout.NORTH);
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
		onPlansUpdated.accept(Collections.unmodifiableList(new ArrayList<>(opportunities)));
		freshness.setText(priceUpdatedAt(response.priceUpdatedAt));
		summary.setText(opportunities.size() + " public opportunities · historical estimates");
		if (expandedPlanId != null && find(expandedPlanId) == null)
		{
			expandedPlanId = null;
		}
		bannerSlot.removeAll();
		if (stale || Boolean.TRUE.equals(response.stale))
		{
			String warning = stale
				? "Showing a cached snapshot; prices may no longer be current"
				: "The feed marks its market data as stale";
			bannerSlot.add(new StateBanner("Stale arbitrage data · Pilot prices may mislead",
				java.util.Arrays.asList(warning, "Historical results are not guaranteed fills or earnings"),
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
		updatePilotStatus();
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
		status.revalidate();
		status.repaint();
	}

	private void updatePilotStatus()
	{
		TimeArbitrageResponse.Opportunity active = activePlanId == null ? null : find(activePlanId);
		pilotStatus.setVisible(active != null);
		if (active != null)
		{
			pilotStatusLabel.setText("Pilot active · " + active.name);
			pilotStatusLabel.setToolTipText("Press E in " + active.name
				+ "'s matching Grand Exchange price prompt. Offers are never submitted.");
			stopPilotButton.getAccessibleContext().setAccessibleName("Stop Pilot for " + active.name);
		}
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

			JPanel prices = new JPanel(new GridLayout(0, 1));
			prices.setOpaque(false);
			JLabel buyEstimate = new JLabel("Buy " + pilotEstimate(opportunity.expectedBuyGp));
			JLabel sellEstimate = new JLabel("Sell " + pilotEstimate(opportunity.expectedSellGp));
			buyEstimate.setFont(theme.smallFont);
			sellEstimate.setFont(theme.smallFont);
			buyEstimate.setForeground(theme.BODY);
			sellEstimate.setForeground(theme.BODY);
			prices.add(buyEstimate);
			prices.add(sellEstimate);
			add(prices, BorderLayout.CENTER);

			if (expanded)
			{
				JPanel details = new JPanel(new BorderLayout(0, 4));
				details.setOpaque(false);
				JPanel facts = new JPanel(new GridLayout(0, 2, 4, 2));
				facts.setOpaque(false);
				addFact(facts, "Expected net", decimalGp(opportunity.expectedNetGp));
				addFact(facts, "Expected net %", percent(opportunity.expectedNetPct));
				addFact(facts, "Trades / wins", number(opportunity.trades) + " / " + number(opportunity.wins));
				addFact(facts, "Win rate", percent(opportunity.winPct));
				addFactIfPresent(facts, "Confidence", score(opportunity.confidenceScore));
				addFactIfPresent(facts, "Quality", score(opportunity.qualityScore));
				addFactIfPresent(facts, "Cycles", number(opportunity.trainingCycles));
				addFactIfPresent(facts, "Hold", hours(opportunity.holdHours));
				addFact(facts, "24h volume", number(opportunity.volume24h));
				addFact(facts, "Buy limit", number(opportunity.buyLimit));
				addFactIfPresent(facts, "Avg net %", percent(opportunity.avgNetPct));
				addFactIfPresent(facts, "Worst %", percent(opportunity.worstNetPct));
				addFactIfPresent(facts, "Avg loss %", percent(opportunity.averageLossPct));
				addFactIfPresent(facts, "Losses >5%", lossSummary(opportunity));
				addFactIfPresent(facts, "Net/limit", decimalGp(opportunity.perLimit));
				addFact(facts, "Buy time", planHour(opportunity.buyHour));
				addFact(facts, "Sell time", planHour(opportunity.sellHour));
				addFactIfPresent(facts, "Recent 14 (old→new)", recentOutcomes(opportunity.last14));
				details.add(facts, BorderLayout.CENTER);
				JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
				actions.setOpaque(false);
				JButton pilot = new JButton(isPilotActive(opportunity) ? "Stop pilot" : "Pilot");
				pilot.setFont(theme.smallFont);
				pilot.setToolTipText("Press E in the matching Grand Exchange setup to fill the plan price. "
					+ "GpPilot will not submit an offer.");
				pilot.setEnabled(hasUsablePlanPrice(opportunity));
				if (!pilot.isEnabled())
				{
					pilot.setToolTipText("Pilot needs a positive whole-GP buy or sell estimate.");
				}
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
			return usablePilotPrice(opportunity.expectedBuyGp) || usablePilotPrice(opportunity.expectedSellGp);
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

	private void addFactIfPresent(JPanel facts, String label, String value)
	{
		if (value != null && !value.isEmpty() && !"—".equals(value))
		{
			addFact(facts, label, value);
		}
	}

	private static boolean positive(Double value)
	{
		return value != null && Double.isFinite(value) && value > 0;
	}

	private static boolean usablePilotPrice(Double value)
	{
		return positive(value) && value.longValue() > 0;
	}

	static String priceUpdatedAt(String value)
	{
		if (value == null || value.trim().isEmpty())
		{
			return "Price update time unavailable";
		}
		try
		{
			DateTimeFormatter formatter = DateTimeFormatter.ofPattern("d MMM uuuu HH:mm 'UTC'", Locale.ROOT)
				.withZone(ZoneOffset.UTC);
			return "Price data: " + formatter.format(Instant.parse(value));
		}
		catch (DateTimeParseException e)
		{
			return "Price update time unavailable";
		}
	}

	static String pilotEstimate(Double value)
	{
		if (value == null || !Double.isFinite(value) || value <= 0)
		{
			return "—";
		}
		String estimate = decimalNumber(value);
		long wholeGp = value.longValue();
		if (value == (double) wholeGp)
		{
			return Format.exactGp(wholeGp);
		}
		return "≈ " + estimate + " gp · Pilot: " + Format.exactGp(wholeGp);
	}

	private static String decimalGp(Double value)
	{
		return value == null || !Double.isFinite(value) ? "—" : "≈ " + decimalNumber(value) + " gp";
	}

	static String signedGp(Double value)
	{
		if (value == null || !Double.isFinite(value))
		{
			return "—";
		}
		return (value < 0 ? "−" : "+") + decimalNumber(Math.abs(value)) + " gp";
	}

	private static String decimalNumber(double value)
	{
		DecimalFormat format = new DecimalFormat("#,##0.######",
			DecimalFormatSymbols.getInstance(Locale.US));
		return format.format(value);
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

	private static String score(Integer value)
	{
		return value == null ? "—" : value + "/100";
	}

	private static String hours(Integer value)
	{
		return value == null || value < 0 ? "—" : value + " h";
	}

	private static String lossSummary(TimeArbitrageResponse.Opportunity opportunity)
	{
		if (opportunity.lostOver5Count == null && opportunity.lostOver5Pct == null)
		{
			return "—";
		}
		String count = opportunity.lostOver5Count == null ? "—" : number(opportunity.lostOver5Count);
		String percentage = opportunity.lostOver5Pct == null ? "—" : percent(opportunity.lostOver5Pct);
		return count + " (" + percentage + ")";
	}

	private static String recentOutcomes(List<String> outcomes)
	{
		if (outcomes == null || outcomes.isEmpty())
		{
			return "—";
		}
		List<String> labels = new ArrayList<>();
		for (String outcome : outcomes)
		{
			if ("win".equalsIgnoreCase(outcome))
			{
				labels.add("W");
			}
			else if ("loss".equalsIgnoreCase(outcome))
			{
				labels.add("L");
			}
			else
			{
				labels.add("·");
			}
		}
		return String.join("", labels);
	}
}
