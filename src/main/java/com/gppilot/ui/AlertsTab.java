package com.gppilot.ui;

import com.gppilot.api.GpPilotClient;
import com.gppilot.api.dto.AlertItem;
import java.awt.BorderLayout;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.game.ItemManager;

public final class AlertsTab extends JPanel
{
	private final GpPilotTheme theme;
	private final ResultList results;
	private final JPanel disabled = new JPanel(new BorderLayout(0, 6));
	private final JLabel warning = new JLabel();

	public AlertsTab(GpPilotTheme theme, ItemManager itemManager, BiConsumer<Integer, Boolean> onAlertFilter,
		Runnable enableAlerts)
	{
		this(theme, itemManager, null, onAlertFilter, enableAlerts);
	}

	public AlertsTab(GpPilotTheme theme, ItemManager itemManager, ItemIconLoader iconLoader,
		BiConsumer<Integer, Boolean> onAlertFilter, Runnable enableAlerts)
	{
		this(theme, itemManager, iconLoader, onAlertFilter, null, enableAlerts);
	}

	public AlertsTab(GpPilotTheme theme, ItemManager itemManager, ItemIconLoader iconLoader,
		BiConsumer<Integer, Boolean> onAlertFilter, BiConsumer<Integer, String> onSearchInGrandExchange,
		Runnable enableAlerts)
	{
		super(new BorderLayout());
		this.theme = theme;
		setOpaque(false);
		results = new ResultList(GpPilotClient.Tab.ALERTS, theme, itemManager, iconLoader, onAlertFilter,
			onSearchInGrandExchange);
		warning.setFont(theme.smallFont);
		warning.setForeground(theme.WARNING);
		warning.setVisible(false);
		JLabel message = new JLabel("Alerts are off", JLabel.CENTER);
		message.setFont(theme.titleFont);
		message.setForeground(theme.SECONDARY);
		JLabel description = new JLabel("Get notifications when a good flip appears. Chat messages are optional.", JLabel.CENTER);
		description.setFont(theme.bodyFont);
		description.setForeground(theme.SECONDARY);
		JPanel center = new JPanel(new BorderLayout(0, 8));
		center.setOpaque(false);
		center.add(message, BorderLayout.NORTH);
		center.add(description, BorderLayout.CENTER);
		JButton enable = new JButton("Turn on alerts");
		enable.setForeground(theme.ACCENT);
		enable.setBorder(javax.swing.BorderFactory.createLineBorder(theme.ACCENT));
		enable.setContentAreaFilled(false);
		enable.addActionListener(event -> enableAlerts.run());
		disabled.setOpaque(false);
		disabled.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 12, 0, 12));
		disabled.add(center, BorderLayout.CENTER);
		disabled.add(enable, BorderLayout.SOUTH);
		add(warning, BorderLayout.NORTH);
		add(results, BorderLayout.CENTER);
	}

	public void setEnabled(boolean enabled)
	{
		results.setVisible(enabled);
		disabled.setVisible(!enabled);
		if (!enabled && disabled.getParent() != this) add(disabled, BorderLayout.CENTER);
		if (enabled && disabled.getParent() == this) remove(disabled);
		revalidate();
		repaint();
	}

	public void update(List<AlertItem> items, Set<String> unseen)
	{
		results.render(items == null ? Collections.emptyList() : items, 0, unseen, false, false);
	}

	public ResultList getResults()
	{
		return results;
	}

	public void setWarning(String message)
	{
		warning.setText(message == null ? "" : message);
		warning.setVisible(message != null && !message.isEmpty());
		revalidate();
		repaint();
	}
}
