package com.gppilot.ui;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.runelite.api.Client;
import net.runelite.api.FontID;
import net.runelite.api.ItemComposition;
import net.runelite.api.VarClientInt;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ItemManager;

public final class GeSearchSuggestion
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GeSearchSuggestion.class);

	private static final int INPUT_TYPE_GE_ITEM_SEARCH = 14;
	private static final int GE_SELECT_SCRIPT = 754;
	private static final int GE_SELECT_OP = 84;
	private static final int GE_SELECT_KEY = -2147483640;
	private static final String SUGGESTION_LABEL = "GpPilot item:";
	private static final String NAME_COLOR = "ff9040";

	private static final int ROW_CHILD = 0;
	private static final int LABEL_CHILD = 1;
	private static final int NAME_CHILD = 2;
	private static final int ICON_CHILD = 3;

	private final Client client;
	private final ClientThread clientThread;
	private final Notifier notifier;
	private final ItemManager itemManager;
	private final Supplier<Set<Integer>> activeOfferIds;
	private final ManualAssistQueue manualAssistQueue = new ManualAssistQueue();
	private volatile SuggestedItem selectedItem;
	private volatile boolean selectedItemFromQueue;
	private volatile Consumer<ManualAssistQueue.State> queueStateListener = ignored -> { };
	private boolean searchOpen;
	private InjectedRow injectedRow;
	private InjectedRow reusableCreatedRow;

	public GeSearchSuggestion(Client client, ClientThread clientThread, Notifier notifier, ItemManager itemManager,
		Supplier<Set<Integer>> activeOfferIds)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.notifier = notifier;
		this.itemManager = itemManager;
		this.activeOfferIds = activeOfferIds;
	}

	public void selectItem(int itemId, String itemName)
	{
		selectedItem = null;
		selectedItemFromQueue = false;
		clientThread.invokeLater(() ->
		{
			SuggestedItem item = validatedItem(itemId, itemName);
			if (item == null)
			{
				return;
			}

			manualAssistQueue.removeItem(itemId);
			selectedItem = item;
			selectedItemFromQueue = false;
			publishQueueState();
			log.debug("Queued GE search suggestion for item {} ({})", item.itemName, item.itemId);
			notifier.notify("GpPilot: " + item.itemName
				+ " is queued. Open GE item search and click the GpPilot item row.");
			showSuggestionIfActive();
		});
	}

	public void queueRecommendation(int itemId, String itemName, Double score)
	{
		clientThread.invokeLater(() ->
		{
			SuggestedItem item = validatedItem(itemId, itemName);
			if (item == null || !manualAssistQueue.enqueue(item.itemId, item.itemName, score, getActiveOfferIds()))
			{
				return;
			}

			updateQueuedSuggestion();
			publishQueueState();
			showSuggestionIfActive();
		});
	}

	private SuggestedItem validatedItem(int itemId, String itemName)
	{
		if (itemId <= 0 || itemId >= client.getItemCount())
		{
			log.debug("Ignoring invalid GE search suggestion item ID {}", itemId);
			return null;
		}

		ItemComposition composition = itemManager.getItemComposition(itemId);
		String validatedName = validateItemName(itemId, itemName, composition == null ? null : composition.getName(),
			client.getItemCount());
		if (validatedName == null || composition == null || !composition.isGeTradeable())
		{
			log.debug("Ignoring invalid GE search suggestion for item {} ({})", itemName, itemId);
			return null;
		}

		return new SuggestedItem(itemId, validatedName);
	}

	public void setQueueStateListener(Consumer<ManualAssistQueue.State> listener)
	{
		queueStateListener = listener == null ? ignored -> { } : listener;
		publishQueueState();
	}

	public ManualAssistQueue.State getQueueState()
	{
		return manualAssistQueue.getState();
	}

	public void skipQueuedItem()
	{
		clientThread.invokeLater(() ->
		{
			ManualAssistQueue.State before = manualAssistQueue.getState();
			manualAssistQueue.skipCurrent();
			if (selectedItemFromQueue && before.current != null
				&& selectedItem != null && selectedItem.itemId == before.current.itemId)
			{
				selectedItem = null;
				selectedItemFromQueue = false;
			}
			updateQueuedSuggestion();
			publishQueueState();
			showSuggestionIfActive();
		});
	}

	public void toggleQueuedItemPin()
	{
		clientThread.invokeLater(() ->
		{
			manualAssistQueue.togglePinned();
			publishQueueState();
		});
	}

	public void setQueuePaused(boolean paused)
	{
		clientThread.invokeLater(() ->
		{
			manualAssistQueue.setPaused(paused);
			publishQueueState();
		});
	}

	public void removeQueuedItems(Set<Integer> activeItemIds)
	{
		Set<Integer> activeIds = activeItemIds == null ? Collections.emptySet() : activeItemIds;
		clientThread.invokeLater(() ->
		{
			if (manualAssistQueue.removeActiveItems(activeIds))
			{
				updateQueuedSuggestion();
				publishQueueState();
				showSuggestionIfActive();
			}
		});
	}

	public void clearQueuedRecommendations()
	{
		clientThread.invokeLater(() ->
		{
			manualAssistQueue.clear();
			if (selectedItemFromQueue)
			{
				selectedItem = null;
				selectedItemFromQueue = false;
				if (searchOpen)
				{
					restoreInjectedRow();
				}
			}
			publishQueueState();
		});
	}

	private void updateQueuedSuggestion()
	{
		ManualAssistQueue.State state = manualAssistQueue.getState();
		if (selectedItemFromQueue || selectedItem == null)
		{
			selectedItem = state.current == null ? null
				: new SuggestedItem(state.current.itemId, state.current.itemName);
			selectedItemFromQueue = state.current != null;
			if (selectedItem == null && searchOpen)
			{
				restoreInjectedRow();
			}
		}
	}

	private Set<Integer> getActiveOfferIds()
	{
		Set<Integer> activeIds = activeOfferIds == null ? null : activeOfferIds.get();
		return activeIds == null ? Collections.emptySet() : activeIds;
	}

	private void publishQueueState()
	{
		queueStateListener.accept(manualAssistQueue.getState());
	}

	static String validateItemName(int itemId, String itemName, String canonicalName, int itemCount)
	{
		if (itemId <= 0 || itemId >= itemCount || itemName == null || canonicalName == null)
		{
			return null;
		}

		String requestedName = itemName.trim();
		String normalizedCanonicalName = canonicalName.trim();
		if (requestedName.isEmpty() || normalizedCanonicalName.isEmpty()
			|| "Unknown item".equalsIgnoreCase(requestedName)
			|| !requestedName.equalsIgnoreCase(normalizedCanonicalName))
		{
			return null;
		}

		return normalizedCanonicalName;
	}

	public void onInputTypeChanged(int inputType)
	{
		if (inputType == INPUT_TYPE_GE_ITEM_SEARCH)
		{
			searchOpen = true;
			clientThread.invokeLater(this::showSuggestionIfActive);
		}
		else if (searchOpen)
		{
			closeSearch();
		}
	}

	public void onClientTick()
	{
		int inputType = client.getVarcIntValue(VarClientInt.INPUT_TYPE);
		if (inputType == INPUT_TYPE_GE_ITEM_SEARCH)
		{
			searchOpen = true;
			showSuggestionIfActive();
		}
		else if (searchOpen)
		{
			closeSearch();
		}
	}

	public void close()
	{
		selectedItem = null;
		selectedItemFromQueue = false;
		clientThread.invokeLater(() ->
		{
			searchOpen = false;
			restoreInjectedRow();
			if (reusableCreatedRow != null)
			{
				hideRow(reusableCreatedRow);
				reusableCreatedRow = null;
			}
			manualAssistQueue.clear();
			publishQueueState();
		});
	}

	private void closeSearch()
	{
		searchOpen = false;
		if (selectedItemFromQueue && selectedItem != null
			&& client.getVarpValue(VarPlayerID.GE_LAST_SEARCHED) == selectedItem.itemId)
		{
			manualAssistQueue.consumeCurrent(selectedItem.itemId);
			publishQueueState();
		}
		selectedItem = null;
		selectedItemFromQueue = false;
		restoreInjectedRow();
	}

	private void showSuggestionIfActive()
	{
		Set<Integer> activeIds = getActiveOfferIds();
		if (manualAssistQueue.removeActiveItems(activeIds))
		{
			updateQueuedSuggestion();
			publishQueueState();
		}
		if (selectedItem == null)
		{
			updateQueuedSuggestion();
		}
		SuggestedItem item = selectedItem;
		if (!searchOpen || item == null
			|| client.getVarcIntValue(VarClientInt.INPUT_TYPE) != INPUT_TYPE_GE_ITEM_SEARCH)
		{
			return;
		}

		Widget results = client.getWidget(InterfaceID.Chatbox.MES_LAYER_SCROLLCONTENTS);
		if (results == null || results.isHidden())
		{
			return;
		}

		if (injectedRow != null && injectedRow.container != results)
		{
			restoreInjectedRow();
		}
		if (reusableCreatedRow != null && reusableCreatedRow.container != results)
		{
			reusableCreatedRow = null;
		}

		InjectedRow existingRow = injectedRow != null && injectedRow.container == results
			? injectedRow : reusableCreatedRow != null && reusableCreatedRow.container == results
				? reusableCreatedRow : null;

		Widget existingLabel = results.getChild(LABEL_CHILD);
		if (isSuggestionRow(existingLabel))
		{
			injectedRow = rowFromContainer(results, existingRow == null || existingRow.created,
				existingRow == null ? null : existingRow.previous);
			if (injectedRow != null)
			{
				reusableCreatedRow = null;
				updateRow(injectedRow, item);
				return;
			}
		}

		if (injectedRow != null)
		{
			if (injectedRow.container != results)
			{
				restoreInjectedRow();
			}
			else
			{
				injectedRow = null;
			}
		}
		if (reusableCreatedRow != null)
		{
			reusableCreatedRow = null;
		}

		if (previousSearchRowVisible())
		{
			injectedRow = repurposePreviousSearchRow(results, item);
		}
		if (injectedRow == null)
		{
			injectedRow = createSuggestionRow(results, item);
		}
		if (injectedRow != null)
		{
			log.debug("Added GE search suggestion for item {} ({})", item.itemName, item.itemId);
		}
	}

	private boolean previousSearchRowVisible()
	{
		return client.getVarpValue(VarPlayerID.GE_LAST_SEARCHED) != -1
			&& client.getVarbitValue(VarbitID.DISABLE_LAST_SEARCHED) == 0;
	}

	private InjectedRow repurposePreviousSearchRow(Widget results, SuggestedItem item)
	{
		InjectedRow row = rowFromContainer(results, false, null);
		if (row == null)
		{
			return null;
		}

		row.previous = new PreviousSearchRow(row.row.getName(), row.label.getText(),
			row.label.getOriginalWidth(), row.label.getXTextAlignment(),
			row.name.getText(), row.icon.getItemId(), row.row.getActions(), row.row.getOnOpListener(),
			row.row.getOnKeyListener(), row.row.hasListener(), row.row.isHidden(), row.label.isHidden(),
			row.name.isHidden(), row.icon.isHidden());
		updateRow(row, item);
		return row;
	}

	private InjectedRow createSuggestionRow(Widget results, SuggestedItem item)
	{
		Widget row = results.createChild(ROW_CHILD, WidgetType.RECTANGLE);
		row.setTextColor(0xFFFFFF);
		row.setOpacity(255);
		row.setFilled(true);
		row.setOriginalX(114);
		row.setOriginalY(0);
		row.setOriginalWidth(256);
		row.setOriginalHeight(32);
		row.setOnMouseOverListener((JavaScriptCallback) event -> row.setOpacity(200));
		row.setOnMouseLeaveListener((JavaScriptCallback) event -> row.setOpacity(255));
		row.revalidate();

		Widget label = results.createChild(LABEL_CHILD, WidgetType.TEXT);
		label.setFontId(FontID.PLAIN_12);
		label.setOriginalX(114);
		label.setOriginalY(0);
		label.setOriginalWidth(95);
		label.setOriginalHeight(32);
		label.setYTextAlignment(WidgetTextAlignment.CENTER);
		label.revalidate();

		Widget name = results.createChild(NAME_CHILD, WidgetType.TEXT);
		name.setFontId(FontID.PLAIN_12);
		name.setOriginalX(254);
		name.setOriginalY(0);
		name.setOriginalWidth(116);
		name.setOriginalHeight(32);
		name.setYTextAlignment(WidgetTextAlignment.CENTER);
		name.revalidate();

		Widget icon = results.createChild(ICON_CHILD, WidgetType.GRAPHIC);
		icon.setItemQuantity(1);
		icon.setItemQuantityMode(0);
		icon.setRotationX(550);
		icon.setModelZoom(1031);
		icon.setBorderType(1);
		icon.setOriginalX(214);
		icon.setOriginalY(0);
		icon.setOriginalWidth(36);
		icon.setOriginalHeight(32);
		icon.revalidate();

		InjectedRow created = new InjectedRow(results, row, label, name, icon, true, null);
		updateRow(created, item);
		return created;
	}

	private InjectedRow rowFromContainer(Widget results, boolean created, PreviousSearchRow previous)
	{
		Widget row = results.getChild(ROW_CHILD);
		Widget label = results.getChild(LABEL_CHILD);
		Widget name = results.getChild(NAME_CHILD);
		Widget icon = results.getChild(ICON_CHILD);
		if (row == null || label == null || name == null || icon == null)
		{
			return null;
		}
		return new InjectedRow(results, row, label, name, icon, created, previous);
	}

	private void updateRow(InjectedRow row, SuggestedItem item)
	{
		row.row.setHidden(false);
		row.label.setHidden(false);
		row.name.setHidden(false);
		row.icon.setHidden(false);
		applySelectListener(row.row, item.itemId, item.itemName);
		row.label.setText(SUGGESTION_LABEL);
		row.label.setOriginalWidth(95);
		row.label.setXTextAlignment(WidgetTextAlignment.LEFT);
		row.label.revalidate();
		row.name.setText(item.itemName);
		row.name.revalidate();
		row.icon.setItemId(item.itemId);
		row.icon.revalidate();
	}

	private static boolean isSuggestionRow(Widget label)
	{
		return label != null && SUGGESTION_LABEL.equals(label.getText());
	}

	private void restoreInjectedRow()
	{
		InjectedRow row = injectedRow;
		injectedRow = null;
		if (row == null)
		{
			return;
		}

		if (row.created)
		{
			hideRow(row);
			reusableCreatedRow = row;
			return;
		}

		PreviousSearchRow previous = row.previous;
		if (previous != null)
		{
			row.label.setText(previous.labelText);
			row.label.setOriginalWidth(previous.labelWidth);
			row.label.setXTextAlignment(previous.labelAlignment);
			row.name.setText(previous.itemName);
			row.icon.setItemId(previous.itemId);
			row.row.setName(previous.rowName);
			row.row.setOnOpListener(previous.onOpListener);
			row.row.setOnKeyListener(previous.onKeyListener);
			row.row.setHasListener(previous.hasListener);
			row.row.clearActions();
			if (previous.actions != null)
			{
				for (int i = 0; i < previous.actions.length; i++)
				{
					row.row.setAction(i, previous.actions[i]);
				}
			}
			row.row.setHidden(previous.rowHidden);
			row.label.setHidden(previous.labelHidden);
			row.name.setHidden(previous.nameHidden);
			row.icon.setHidden(previous.iconHidden);
			row.label.revalidate();
			row.name.revalidate();
			row.icon.revalidate();
			row.container.revalidate();
		}
	}

	private static void hideRow(InjectedRow row)
	{
		row.row.setHidden(true);
		row.label.setHidden(true);
		row.name.setHidden(true);
		row.icon.setHidden(true);
		row.container.revalidate();
	}

	private static void applySelectListener(Widget row, int itemId, String itemName)
	{
		row.setHasListener(true);
		row.setName("<col=" + NAME_COLOR + ">" + itemName + "</col>");
		row.setOnOpListener(GE_SELECT_SCRIPT, itemId, GE_SELECT_OP);
		row.setOnKeyListener(GE_SELECT_SCRIPT, itemId, GE_SELECT_KEY);
		row.setAction(0, "Select");
	}

	private static final class SuggestedItem
	{
		private final int itemId;
		private final String itemName;

		private SuggestedItem(int itemId, String itemName)
		{
			this.itemId = itemId;
			this.itemName = itemName;
		}
	}

	private static final class InjectedRow
	{
		private final Widget container;
		private final Widget row;
		private final Widget label;
		private final Widget name;
		private final Widget icon;
		private final boolean created;
		private PreviousSearchRow previous;

		private InjectedRow(Widget container, Widget row, Widget label, Widget name, Widget icon,
			boolean created, PreviousSearchRow previous)
		{
			this.container = container;
			this.row = row;
			this.label = label;
			this.name = name;
			this.icon = icon;
			this.created = created;
			this.previous = previous;
		}
	}

	private static final class PreviousSearchRow
	{
		private final String rowName;
		private final String labelText;
		private final int labelWidth;
		private final int labelAlignment;
		private final String itemName;
		private final int itemId;
		private final String[] actions;
		private final Object[] onOpListener;
		private final Object[] onKeyListener;
		private final boolean hasListener;
		private final boolean rowHidden;
		private final boolean labelHidden;
		private final boolean nameHidden;
		private final boolean iconHidden;

		private PreviousSearchRow(String rowName, String labelText, int labelWidth, int labelAlignment,
			String itemName, int itemId, String[] actions, Object[] onOpListener, Object[] onKeyListener,
			boolean hasListener, boolean rowHidden, boolean labelHidden, boolean nameHidden, boolean iconHidden)
		{
			this.rowName = rowName;
			this.labelText = labelText;
			this.labelWidth = labelWidth;
			this.labelAlignment = labelAlignment;
			this.itemName = itemName;
			this.itemId = itemId;
			this.actions = actions == null ? null : Arrays.copyOf(actions, actions.length);
			this.onOpListener = onOpListener == null ? null : Arrays.copyOf(onOpListener, onOpListener.length);
			this.onKeyListener = onKeyListener == null ? null : Arrays.copyOf(onKeyListener, onKeyListener.length);
			this.hasListener = hasListener;
			this.rowHidden = rowHidden;
			this.labelHidden = labelHidden;
			this.nameHidden = nameHidden;
			this.iconHidden = iconHidden;
		}
	}
}
