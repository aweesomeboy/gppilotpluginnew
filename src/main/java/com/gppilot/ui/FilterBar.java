package com.gppilot.ui;

import com.gppilot.GpPilotConfig;
import com.gppilot.api.GpPilotClient;
import com.gppilot.util.Debouncer;
import com.gppilot.util.Format;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;

public final class FilterBar extends JPanel
{
	private static final String PLACEHOLDER = "Search items…";
	private static final String HERB_CATEGORY_SEARCH_TERM = "grimy";
	private static final Map<String, String> SEARCH_ALIASES = createSearchAliases();
	private final GpPilotClient.Tab tab;
	private final GpPilotConfig config;
	private final GpPilotTheme theme;
	private final Consumer<Boolean> onChanged;
	private final Runnable onQuerySuperseded;
	private final Debouncer debouncer;
	private final JComboBox<String> category = new JComboBox<>();
	private final JComboBox<String> sort = new JComboBox<>();
	private final JButton direction = new JButton("↓");
	private final JTextField search = new JTextField();
	private final JTextField cash = new JTextField(8);
	private final JComboBox<GpPilotConfig.Membership> membership = new JComboBox<>(GpPilotConfig.Membership.values());
	private final JComboBox<GpPilotConfig.RiskProfile> risk = new JComboBox<>(GpPilotConfig.RiskProfile.values());
	private final JComboBox<String> mode = new JComboBox<>(new String[]{"instant", "patient"});
	private final JCheckBox profitable = new JCheckBox("Profitable only");
	private final JPanel advanced = new JPanel(new GridLayout(0, 1, 4, 4));
	private final Map<String, JTextField> thresholds = new LinkedHashMap<>();
	private final Map<JTextField, JLabel> validationMessages = new LinkedHashMap<>();
	private final JLabel activeFilters = new JLabel();
	private JButton resetButton;
	private JButton filtersToggle;
	private JButton sortMenu;
	private JPanel rows;
	private final Map<String, JToggleButton> categoryButtons = new LinkedHashMap<>();
	private final Border normalBorder = BorderFactory.createLineBorder(GpPilotTheme.BORDER);
	private boolean descending = true;
	private boolean filtersExpanded;
	private boolean searchPlaceholder = true;
	private boolean adjustingSort;
	private boolean adjustingFilters;

	public FilterBar(GpPilotClient.Tab tab, GpPilotConfig config, GpPilotTheme theme,
		ScheduledExecutorService executor, Consumer<Boolean> onChanged)
	{
		this(tab, config, theme, executor, onChanged, () -> { });
	}

	public FilterBar(GpPilotClient.Tab tab, GpPilotConfig config, GpPilotTheme theme,
		ScheduledExecutorService executor, Consumer<Boolean> onChanged, Runnable onQuerySuperseded)
	{
		super(new BorderLayout(0, 4));
		this.tab = tab;
		this.config = config;
		this.theme = theme;
		this.onChanged = onChanged;
		this.onQuerySuperseded = onQuerySuperseded;
		this.debouncer = new Debouncer(executor);
		setOpaque(false);
		build();
	}

	public Map<String, Object> parameters()
	{
		Map<String, Object> params = new LinkedHashMap<>();
		String categoryValue = (String) category.getSelectedItem();
		if (categoryValue != null) params.put(tab == GpPilotClient.Tab.FLUX ? "radar" : "category", categoryValue);
		String selectedSort = (String) sort.getSelectedItem();
		if (selectedSort != null) params.put("sort", selectedSort);
		params.put("direction", descending ? "desc" : "asc");
		if (!searchPlaceholder && !search.getText().trim().isEmpty())
		{
			params.put("q", normalizeSearchQuery(search.getText()));
		}
		OptionalLong cashValue = Format.parseCash(cash.getText());
		if (cashValue.isPresent() && cashValue.getAsLong() > 0) params.put("cash", cashValue.getAsLong());
		GpPilotConfig.Membership selectedMembership = (GpPilotConfig.Membership) membership.getSelectedItem();
		if (selectedMembership != null) params.put("membership", selectedMembership.name().toLowerCase());
		if (tab == GpPilotClient.Tab.FLIPS)
		{
			GpPilotConfig.RiskProfile selectedRisk = (GpPilotConfig.RiskProfile) risk.getSelectedItem();
			if (selectedRisk != null) params.put("risk", selectedRisk.name().toLowerCase());
		}
		if (tab == GpPilotClient.Tab.ALCH) params.put("mode", mode.getSelectedItem());
		if (profitable.isSelected()) params.put("profitable", true);
		for (Map.Entry<String, JTextField> field : thresholds.entrySet())
		{
			String value = field.getValue().getText().trim();
			if (!value.isEmpty())
			{
				try
				{
					double number = Double.parseDouble(value);
					if (Double.isFinite(number) && number > 0) params.put(field.getKey(), number);
				}
				catch (NumberFormatException ignored)
				{
					// Invalid values are marked on the field and never sent.
				}
			}
		}
		return params;
	}

	boolean isHerbCategoryQuery()
	{
		String query = search.getText().trim();
		return !searchPlaceholder && ("herb".equalsIgnoreCase(query) || "herbs".equalsIgnoreCase(query));
	}

	public void reset()
	{
		adjustingFilters = true;
		category.setSelectedIndex(0);
		updateCategoryChips();
		applyDefaultSort();
		descending = true;
		direction.setText("↓");
		setSearchText("");
		cash.setText(config.cashStack() > 0 ? Integer.toString(config.cashStack()) : "");
		membership.setSelectedItem(config.membership());
		risk.setSelectedItem(config.riskProfile());
		mode.setSelectedItem("instant");
		profitable.setSelected(false);
		for (JTextField field : thresholds.values())
		{
			field.setText("");
			setValid(field, true);
		}
		adjustingFilters = false;
		notifyChanged(false);
	}

	public void markRejected(List<String> details)
	{
		for (Map.Entry<String, JTextField> entry : thresholds.entrySet())
		{
			for (String detail : details)
			{
				if (detail.toLowerCase(java.util.Locale.ROOT).contains(entry.getKey().toLowerCase(java.util.Locale.ROOT)))
				{
					setValid(entry.getValue(), false, detail);
				}
			}
		}
	}

	public void clearErrors()
	{
		for (JTextField field : validationMessages.keySet()) setValid(field, true);
	}

	public void applyConfigDefaults()
	{
		adjustingFilters = true;
		cash.setText(config.cashStack() > 0 ? Integer.toString(config.cashStack()) : "");
		membership.setSelectedItem(config.membership());
		risk.setSelectedItem(config.riskProfile());
		adjustingFilters = false;
		updateActiveFilterCount();
	}

	private void build()
	{
		populateCategories();
		populateSorts();
		styleCombo(category);
		styleCombo(sort);
		direction.setFont(theme.smallFont);
		direction.setForeground(theme.PRIMARY);
		direction.setBackground(theme.CARD);
		direction.setToolTipText("Toggle sort direction");
		direction.addActionListener(event -> {
			descending = !descending;
			direction.setText(descending ? "↓" : "↑");
			updateSortButton();
			notifyChanged(false);
		});

		search.setFont(theme.bodyFont);
		search.setForeground(theme.SECONDARY);
		search.setToolTipText("Search names or category aliases (runes, herbs, seeds, ores); results follow the selected GpPilot feed");
		JButton clear = new JButton("×");
		clear.setToolTipText("Clear search");
		clear.setFont(theme.bodyFont);
		clear.setForeground(theme.SECONDARY);
		clear.setContentAreaFilled(false);
		clear.setBorderPainted(false);
		clear.setVisible(false);
		search.setText(PLACEHOLDER);
		cash.setText(config.cashStack() > 0 ? Integer.toString(config.cashStack()) : "");
		search.addFocusListener(new FocusAdapter()
		{
			@Override public void focusGained(FocusEvent event)
			{
				if (searchPlaceholder)
				{
					search.setText("");
					searchPlaceholder = false;
					search.setForeground(theme.PRIMARY);
				}
			}
			@Override public void focusLost(FocusEvent event)
			{
				if (search.getText().isEmpty())
				{
					search.setText(PLACEHOLDER);
					searchPlaceholder = true;
					search.setForeground(theme.SECONDARY);
				}
			}
		});
		search.addActionListener(event -> {
			debouncer.cancel();
			notifyChanged(false);
		});
		search.addKeyListener(new java.awt.event.KeyAdapter()
		{
			@Override public void keyPressed(java.awt.event.KeyEvent event)
			{
				if (event.getKeyCode() == java.awt.event.KeyEvent.VK_ESCAPE)
				{
					setSearchText("");
					notifyChanged(false);
				}
			}
		});
		search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener()
		{
			private void changed()
			{
				clear.setVisible(!searchPlaceholder && !search.getText().isEmpty());
				if (!searchPlaceholder)
				{
					onQuerySuperseded.run();
					debouncer.submit(() -> SwingUtilities.invokeLater(() -> notifyChanged(false)), 250, TimeUnit.MILLISECONDS);
				}
			}
			@Override public void insertUpdate(javax.swing.event.DocumentEvent event) { changed(); }
			@Override public void removeUpdate(javax.swing.event.DocumentEvent event) { changed(); }
			@Override public void changedUpdate(javax.swing.event.DocumentEvent event) { changed(); }
		});
		clear.addActionListener(event -> {
			setSearchText("");
			notifyChanged(false);
		});
		JPanel searchRow = new JPanel(new BorderLayout(4, 0));
		searchRow.setOpaque(false);
		JLabel magnifier = new JLabel("⌕");
		magnifier.setForeground(theme.SECONDARY);
		searchRow.add(magnifier, BorderLayout.WEST);
		searchRow.add(search, BorderLayout.CENTER);
		searchRow.add(clear, BorderLayout.EAST);

		filtersToggle = new JButton("Filters");
		filtersToggle.setFont(theme.smallFont);
		filtersToggle.setForeground(theme.BODY);
		filtersToggle.setBackground(theme.INPUT_BACKGROUND);
		filtersToggle.setBorder(BorderFactory.createLineBorder(theme.INPUT_BORDER));
		filtersToggle.setFocusPainted(false);
		filtersToggle.addActionListener(event -> {
			filtersExpanded = !filtersExpanded;
			if (filtersExpanded)
			{
				rows.add(advanced);
			}
			else
			{
				rows.remove(advanced);
			}
			updateActiveFilterCount();
			revalidate();
			repaint();
		});
		resetButton = new JButton("Reset");
		resetButton.setFont(theme.smallFont);
		resetButton.setForeground(theme.ACCENT);
		resetButton.setContentAreaFilled(false);
		resetButton.setBorderPainted(false);
		resetButton.setVisible(false);
		resetButton.addActionListener(event -> reset());
		sortMenu = new JButton();
		sortMenu.setFont(theme.smallFont);
		sortMenu.setForeground(theme.SECONDARY);
		sortMenu.setContentAreaFilled(false);
		sortMenu.setBorderPainted(false);
		sortMenu.addActionListener(event -> showSortPopup());
		updateSortButton();

		rows = new JPanel();
		rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
		rows.setOpaque(false);
		JPanel searchAndFilter = new JPanel(new BorderLayout(4, 0));
		searchAndFilter.setOpaque(false);
		searchAndFilter.add(searchRow, BorderLayout.CENTER);
		searchAndFilter.add(filtersToggle, BorderLayout.EAST);
		addFixedHeightRow(searchAndFilter);

		JPanel chips = new JPanel(new GridLayout(0, 4, 4, 4));
		chips.setOpaque(false);
		String[] chipLabels = tab == GpPilotClient.Tab.FLIPS
			? new String[]{"All", "Volume", "ROI", "Dumps", "Pumps", "Safe", "Scalps"}
			: tab == GpPilotClient.Tab.ALCH
				? new String[]{"All", "Volume", "ROI", "Scalps"}
				: new String[]{"All", "Dumps", "Pumps"};
		for (int i = 0; i < category.getItemCount(); i++)
		{
			String value = category.getItemAt(i);
			JToggleButton chip = new JToggleButton(chipLabels[i]);
			chip.setFont(theme.smallFont);
			chip.setForeground(theme.BODY);
			chip.setBackground(theme.INPUT_BACKGROUND);
			chip.setBorder(BorderFactory.createLineBorder(theme.INPUT_BORDER));
			chip.setFocusPainted(false);
			chip.addActionListener(event -> category.setSelectedItem(value));
			categoryButtons.put(value, chip);
			chips.add(chip);
		}
		addFixedHeightRow(chips);
		JPanel filterControls = new JPanel(new BorderLayout(2, 0));
		filterControls.setOpaque(false);
		activeFilters.setFont(theme.smallFont);
		activeFilters.setForeground(theme.SECONDARY);
		filterControls.add(activeFilters, BorderLayout.CENTER);
		filterControls.add(resetButton, BorderLayout.EAST);
		addFixedHeightRow(filterControls);

		JPanel meta = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
		meta.setOpaque(false);
		meta.add(sortMenu);
		addFixedHeightRow(meta);
		advanced.setOpaque(false);
		advanced.setAlignmentX(Component.LEFT_ALIGNMENT);
		buildAdvanced();
		add(rows, BorderLayout.CENTER);

		category.addActionListener(event -> {
			if (adjustingFilters) return;
			adjustingSort = true;
			applyDefaultSort();
			adjustingSort = false;
			updateCategoryChips();
			updateSortButton();
			notifyChanged(false);
		});
		sort.addActionListener(event -> {
			updateSortButton();
			if (!adjustingSort && !adjustingFilters) notifyChanged(false);
		});
		adjustingFilters = true;
		category.setSelectedIndex(0);
		adjustingFilters = false;
		updateCategoryChips();
	}

	private void addFixedHeightRow(JPanel row)
	{
		row.setAlignmentX(Component.LEFT_ALIGNMENT);
		Dimension preferred = row.getPreferredSize();
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, preferred.height));
		rows.add(row);
		rows.add(javax.swing.Box.createVerticalStrut(4));
	}

	private void updateCategoryChips()
	{
		String selected = (String) category.getSelectedItem();
		for (Map.Entry<String, JToggleButton> entry : categoryButtons.entrySet())
		{
			boolean active = entry.getKey().equals(selected);
			entry.getValue().setSelected(active);
			entry.getValue().setForeground(active ? theme.HIGHLIGHT : theme.BODY);
			entry.getValue().setBackground(active ? theme.CHIP_ACTIVE : theme.INPUT_BACKGROUND);
			entry.getValue().setBorder(BorderFactory.createLineBorder(active ? theme.ACCENT : theme.INPUT_BORDER));
		}
	}

	private void updateSortButton()
	{
		if (sortMenu == null) return;
		String selected = (String) sort.getSelectedItem();
		sortMenu.setText("Sort " + title(selected) + " " + (descending ? "↓" : "↑"));
	}

	private void showSortPopup()
	{
		JPopupMenu popup = new JPopupMenu();
		for (int i = 0; i < sort.getItemCount(); i++)
		{
			String value = sort.getItemAt(i);
			javax.swing.JMenuItem item = new javax.swing.JMenuItem(title(value));
			item.addActionListener(event -> sort.setSelectedItem(value));
			popup.add(item);
		}
		popup.addSeparator();
		javax.swing.JMenuItem directionItem = new javax.swing.JMenuItem("Direction " + (descending ? "↓" : "↑"));
		directionItem.addActionListener(event -> direction.doClick());
		popup.add(directionItem);
		popup.show(sortMenu, 0, sortMenu.getHeight());
	}

	private static String title(String value)
	{
		if (value == null || value.isEmpty()) return "Potential";
		String spaced = value.replaceAll("([a-z])([A-Z])", "$1 $2").replace('-', ' ');
		return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
	}

	private void buildAdvanced()
	{
		JPanel common = new JPanel(new GridLayout(0, 2, 4, 4));
		common.setOpaque(false);
		addLabeled(common, "Cash (gp)", withValidation(cash, "Enter a valid cash amount"));
		addLabeled(common, "Membership", membership);
		if (tab == GpPilotClient.Tab.FLIPS) addLabeled(common, "Risk", risk);
		if (tab == GpPilotClient.Tab.ALCH) addLabeled(common, "Alch mode", mode);
		common.add(profitable);
		common.add(new JLabel());
		styleField(cash);
		styleCombo(membership);
		styleCombo(risk);
		styleCombo(mode);
		membership.setSelectedItem(config.membership());
		risk.setSelectedItem(config.riskProfile());
		membership.setRenderer(new ValueRenderer(new String[]{"All", "P2P", "F2P"}));
		risk.setRenderer(new ValueRenderer(new String[]{"Conservative", "Balanced", "Aggressive"}));
		mode.setRenderer(new ValueRenderer(new String[]{"Instant", "Patient"}));
		profitable.setOpaque(false);
		profitable.setForeground(theme.PRIMARY);
		profitable.setFont(theme.bodyFont);
		profitable.addActionListener(event -> notifyChanged(false));
		cash.addActionListener(event -> {
			debouncer.cancel();
			validateCash(true);
		});
		cash.setToolTipText("Cash stack: 5m, 250k, 1.2b, or an exact gp amount");
		cash.getDocument().addDocumentListener(new SimpleDocumentListener(() -> validateCash(false)));
		membership.addActionListener(event -> { if (!adjustingFilters) notifyChanged(false); });
		risk.addActionListener(event -> { if (!adjustingFilters) notifyChanged(false); });
		mode.addActionListener(event -> { if (!adjustingFilters) notifyChanged(false); });
		advanced.add(common);
		switch (tab)
		{
			case FLIPS:
				addPair("Price", "minPrice", "maxPrice", "gp");
				addPair("Profit", "minProfit", "maxProfit", "gp");
				addPair("ROI", "minRoi", "maxRoi", "%");
				addPair("Volume", "minVolume", "maxVolume", "items");
				addPair("Limit", "minLimit", "maxLimit", "items");
				addPair("Confidence", "minConfidence", "maxConfidence", "%");
				break;
			case ALCH:
				addPair("Price", "minPrice", "maxPrice", "gp");
				addPair("Profit", "minProfit", "maxProfit", "gp");
				addPair("ROI", "minRoi", "maxRoi", "%");
				addPair("Hourly", "minHourly", "maxHourly", "gp/h");
				addPair("Volume", "minVolume", "maxVolume", "items");
				addPair("Limit", "minLimit", "maxLimit", "items");
				break;
			case FLUX:
				addPair("Change", "minChange", "maxChange", "%");
				addPair("Spike", "minSpike", "maxSpike", "×");
				addPair("Recent volume", "minRecentVolume", "maxRecentVolume", "items");
				addPair("Confidence", "minConfidence", "maxConfidence", "%");
				addPair("Momentum", "minMomentum", "maxMomentum", "%");
				break;
			default:
				break;
		}
	}

	private void addPair(String label, String min, String max, String unit)
	{
		JPanel pair = new JPanel(new GridLayout(1, 2, 4, 0));
		pair.setOpaque(false);
		JTextField minimum = field(unit);
		JTextField maximum = field(unit);
		thresholds.put(min, minimum);
		thresholds.put(max, maximum);
		pair.add(labeledInput("Min " + label, minimum));
		pair.add(labeledInput("Max " + label, maximum));
		advanced.add(pair);
	}

	private JPanel labeledInput(String label, JTextField input)
	{
		JPanel group = new JPanel(new BorderLayout(0, 2));
		group.setOpaque(false);
		JLabel title = new JLabel(label);
		title.setFont(theme.smallFont);
		title.setForeground(theme.SECONDARY);
		group.add(title, BorderLayout.NORTH);
		group.add(withValidation(input, "Enter a non-negative number"), BorderLayout.CENTER);
		return group;
	}

	private JTextField field(String placeholder)
	{
		JTextField input = new JTextField();
		styleField(input);
		input.setToolTipText("Minimum/maximum (" + placeholder + ")");
		input.getDocument().addDocumentListener(new SimpleDocumentListener(() -> {
			validateNumber(input);
			debouncedChanged();
		}));
		return input;
	}

	private void validateNumber(JTextField field)
	{
		String value = field.getText().trim();
		if (value.isEmpty())
		{
			setValid(field, true);
			return;
		}
		try
		{
			double number = Double.parseDouble(value);
			setValid(field, Double.isFinite(number) && number >= 0);
		}
		catch (NumberFormatException e)
		{
			setValid(field, false);
		}
	}

	private void validateCash(boolean immediate)
	{
		String value = cash.getText().trim();
		boolean valid = value.isEmpty() || Format.parseCash(value).isPresent();
		setValid(cash, valid, valid ? null : "Enter a valid cash amount");
		if (immediate) notifyChanged(false);
		else debouncedChanged();
	}

	private void setValid(JTextField field, boolean valid)
	{
		setValid(field, valid, valid ? null : "Invalid value");
	}

	private void setValid(JTextField field, boolean valid, String message)
	{
		field.setBorder(BorderFactory.createLineBorder(valid ? GpPilotTheme.BORDER : GpPilotTheme.ERROR));
		JLabel error = validationMessages.get(field);
		if (error != null)
		{
			error.setText(valid ? "" : message);
			error.setVisible(!valid);
		}
		field.setToolTipText(valid ? null : message);
	}

	private JPanel withValidation(JTextField field, String errorText)
	{
		JPanel wrapper = new JPanel(new BorderLayout(0, 1));
		wrapper.setOpaque(false);
		JLabel error = new JLabel(errorText);
		error.setFont(theme.smallFont);
		error.setForeground(theme.ERROR);
		error.setVisible(false);
		validationMessages.put(field, error);
		wrapper.add(field, BorderLayout.CENTER);
		wrapper.add(error, BorderLayout.SOUTH);
		return wrapper;
	}

	private void populateCategories()
	{
		String[] values = tab == GpPilotClient.Tab.FLIPS
			? new String[]{"all", "high-volume", "high-roi", "dump", "pump", "safe-stable", "quick-scalps"}
			: tab == GpPilotClient.Tab.ALCH
				? new String[]{"all", "high-volume", "high-roi", "quick-scalps"}
				: new String[]{"all", "dump", "pump"};
		String[] labels = tab == GpPilotClient.Tab.FLIPS
			? new String[]{"All", "High volume", "High ROI", "Market dumps", "Market pumps", "Safe & stable", "Quick scalps"}
			: tab == GpPilotClient.Tab.ALCH
				? new String[]{"All", "High volume", "High ROI", "Quick scalps"}
				: new String[]{"All", "Dumps", "Pumps"};
		for (int i = 0; i < values.length; i++) category.addItem(values[i]);
		category.setRenderer(new DisplayRenderer(values, labels));
	}

	private void populateSorts()
	{
		String[] values = tab == GpPilotClient.Tab.FLIPS
			? new String[]{"potential", "name", "profit", "roi", "volume", "low", "limit", "confidence", "momentum", "volumeSpike", "fluxChange"}
			: tab == GpPilotClient.Tab.ALCH
				? new String[]{"alchProfit", "name", "buyPrice", "highalch", "alchCost", "alchRoi", "alchHourly", "limit", "alchLimitProfit", "quantity", "volume", "lastTrade"}
				: new String[]{"volumeSpike", "name", "high", "low", "fluxChange", "momentum", "recentVolume", "volume", "confidence", "lastTrade"};
		for (String value : values) sort.addItem(value);
		String[] labels = new String[values.length];
		for (int i = 0; i < values.length; i++)
		{
			labels[i] = values[i].replaceAll("([a-z])([A-Z])", "$1 $2").replace('-', ' ');
			labels[i] = Character.toUpperCase(labels[i].charAt(0)) + labels[i].substring(1);
		}
		sort.setRenderer(new DisplayRenderer(values, labels));
	}

	private void applyDefaultSort()
	{
		String selected = (String) category.getSelectedItem();
		String preferred;
		if (tab == GpPilotClient.Tab.FLIPS)
		{
			switch (selected)
			{
				case "high-volume": preferred = "volume"; break;
				case "high-roi": preferred = "roi"; break;
				case "dump": preferred = "volumeSpike"; break;
				case "pump": preferred = "momentum"; break;
				case "safe-stable": preferred = "confidence"; break;
				default: preferred = "potential";
			}
		}
		else if (tab == GpPilotClient.Tab.ALCH)
		{
			switch (selected)
			{
				case "high-volume": preferred = "volume"; break;
				case "high-roi": preferred = "alchRoi"; break;
				case "quick-scalps": preferred = "alchLimitProfit"; break;
				default: preferred = "alchProfit";
			}
		}
		else
		{
			preferred = "volumeSpike";
		}
		sort.setSelectedItem(preferred);
	}

	private void setSearchText(String value)
	{
		debouncer.cancel();
		searchPlaceholder = value.isEmpty();
		search.setText(searchPlaceholder ? PLACEHOLDER : value);
		search.setForeground(searchPlaceholder ? theme.SECONDARY : theme.PRIMARY);
	}

	static String normalizeSearchQuery(String query)
	{
		if (query == null || query.trim().isEmpty())
		{
			return "";
		}

		List<String> itemTerms = new ArrayList<>();
		List<String> prefixCategoryTerms = new ArrayList<>();
		List<String> categoryTerms = new ArrayList<>();
		for (String term : query.trim().split("\\s+"))
		{
			String normalizedTerm = term.toLowerCase(Locale.ROOT);
			String canonical = SEARCH_ALIASES.get(normalizedTerm);
			if (canonical == null || canonical.equals(normalizedTerm))
			{
				itemTerms.add(term);
			}
			else if (HERB_CATEGORY_SEARCH_TERM.equals(canonical))
			{
				prefixCategoryTerms.add(canonical);
			}
			else
			{
				categoryTerms.add(canonical);
			}
		}

		Map<String, String> orderedTerms = new LinkedHashMap<>();
		for (String term : prefixCategoryTerms)
		{
			orderedTerms.put(term.toLowerCase(Locale.ROOT), term);
		}
		for (String term : itemTerms)
		{
			orderedTerms.put(term.toLowerCase(Locale.ROOT), term);
		}
		for (String term : categoryTerms)
		{
			orderedTerms.put(term.toLowerCase(Locale.ROOT), term);
		}
		return String.join(" ", orderedTerms.values());
	}

	private static Map<String, String> createSearchAliases()
	{
		Map<String, String> aliases = new LinkedHashMap<>();
		addAliases(aliases, "rune", "runes");
		addAliases(aliases, HERB_CATEGORY_SEARCH_TERM, "herb", "herbs");
		addAliases(aliases, "seed", "seeds");
		addAliases(aliases, "ore", "ores");
		addAliases(aliases, "bar", "bars");
		addAliases(aliases, "log", "logs");
		addAliases(aliases, "plank", "planks");
		addAliases(aliases, "potion", "potions");
		addAliases(aliases, "food", "foods");
		addAliases(aliases, "fish", "fishes");
		addAliases(aliases, "ammo", "ammunition");
		addAliases(aliases, "arrow", "arrows");
		addAliases(aliases, "bolt", "bolts");
		addAliases(aliases, "dart", "darts");
		addAliases(aliases, "gem", "gems");
		addAliases(aliases, "jewelry", "jewellery");
		return java.util.Collections.unmodifiableMap(aliases);
	}

	private static void addAliases(Map<String, String> aliases, String canonical, String... variants)
	{
		aliases.put(canonical, canonical);
		for (String variant : variants)
		{
			aliases.put(variant, canonical);
		}
	}

	private void notifyChanged(boolean manual)
	{
		updateActiveFilterCount();
		if (adjustingFilters) return;
		onQuerySuperseded.run();
		onChanged.accept(manual);
	}

	private void updateActiveFilterCount()
	{
		int active = 0;
		String selectedCategory = (String) category.getSelectedItem();
		if (selectedCategory != null && !"all".equals(selectedCategory)) active++;
		if (!searchPlaceholder && !search.getText().trim().isEmpty()) active++;
		if (Format.parseCash(cash.getText()).isPresent() && Format.parseCash(cash.getText()).getAsLong() > 0) active++;
		if (membership.getSelectedItem() != GpPilotConfig.Membership.ALL) active++;
		if (tab == GpPilotClient.Tab.FLIPS && risk.getSelectedItem() != GpPilotConfig.RiskProfile.BALANCED) active++;
		if (tab == GpPilotClient.Tab.ALCH && !"instant".equals(mode.getSelectedItem())) active++;
		if (profitable.isSelected()) active++;
		for (JTextField field : thresholds.values()) if (!field.getText().trim().isEmpty()) active++;
		activeFilters.setText(active == 0 ? "" : active + (active == 1 ? " filter active" : " filters active") + " ·");
		filtersToggle.setText(active == 0 ? "Filters" : "Filters " + active);
		filtersToggle.setForeground(active > 0 ? theme.HIGHLIGHT : theme.BODY);
		filtersToggle.setBackground(active > 0 ? theme.CHIP_ACTIVE : theme.INPUT_BACKGROUND);
		filtersToggle.setBorder(BorderFactory.createLineBorder(active > 0 ? theme.ACCENT : theme.INPUT_BORDER));
		resetButton.setVisible(active > 0);
	}

	private void debouncedChanged()
	{
		if (!adjustingFilters)
		{
			onQuerySuperseded.run();
			debouncer.submit(() -> SwingUtilities.invokeLater(() -> notifyChanged(false)), 250, TimeUnit.MILLISECONDS);
		}
	}

	public void dispose()
	{
		debouncer.cancel();
	}

	private void styleCombo(JComboBox<?> combo)
	{
		combo.setFont(theme.smallFont);
		combo.setForeground(theme.PRIMARY);
		combo.setBackground(theme.CARD);
		combo.setMaximumRowCount(12);
	}

	private void styleField(JTextField field)
	{
		field.setFont(theme.bodyFont);
		field.setForeground(theme.PRIMARY);
		field.setBackground(theme.CARD);
		field.setBorder(normalBorder);
	}

	private static void addLabeled(JPanel parent, String label, java.awt.Component component)
	{
		JPanel group = new JPanel(new BorderLayout(0, 2));
		group.setOpaque(false);
		JLabel title = new JLabel(label);
		group.add(title, BorderLayout.NORTH);
		group.add(component, BorderLayout.CENTER);
		parent.add(group);
	}

	private static final class DisplayRenderer extends javax.swing.DefaultListCellRenderer
	{
		private final String[] values;
		private final String[] labels;
		private DisplayRenderer(String[] values, String[] labels)
		{
			this.values = values;
			this.labels = labels;
		}
		@Override
		public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list, Object value, int index,
			boolean isSelected, boolean cellHasFocus)
		{
			super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
			if (value != null)
			{
				int i = java.util.Arrays.asList(values).indexOf(value.toString());
				if (i >= 0 && i < labels.length) setText(labels[i]);
			}
			return this;
		}
	}

	private static final class ValueRenderer extends javax.swing.DefaultListCellRenderer
	{
		private final String[] labels;
		private ValueRenderer(String[] labels) { this.labels = labels; }
		@Override
		public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list, Object value, int index,
			boolean isSelected, boolean cellHasFocus)
		{
			super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
			if (value instanceof Enum<?>)
			{
				setText(labels[((Enum<?>) value).ordinal()]);
			}
			else if (value != null)
			{
				for (String label : labels)
				{
					if (label.equalsIgnoreCase(value.toString()))
					{
						setText(label);
						break;
					}
				}
			}
			return this;
		}
	}

	private static final class SimpleDocumentListener implements javax.swing.event.DocumentListener
	{
		private final Runnable action;
		private SimpleDocumentListener(Runnable action) { this.action = action; }
		@Override public void insertUpdate(javax.swing.event.DocumentEvent event) { action.run(); }
		@Override public void removeUpdate(javax.swing.event.DocumentEvent event) { action.run(); }
		@Override public void changedUpdate(javax.swing.event.DocumentEvent event) { action.run(); }
	}
}
