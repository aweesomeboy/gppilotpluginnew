package com.gppilot.ui;

import com.gppilot.slots.SlotStatus;
import java.awt.Color;
import java.awt.Font;
import net.runelite.client.ui.FontManager;

public final class GpPilotTheme
{
	public static final Color PANEL = new Color(40, 40, 40);
	public static final Color CARD = new Color(30, 30, 30);
	public static final Color HOVER = new Color(44, 44, 44);
	public static final Color BORDER = new Color(51, 51, 51);
	public static final Color HOVER_BORDER = new Color(68, 68, 68);
	public static final Color ACCENT = new Color(220, 138, 0);
	public static final Color HIGHLIGHT = new Color(255, 176, 0);
	public static final Color LOGO_BOTTOM = new Color(184, 110, 0);
	public static final Color TAB_HIGHLIGHT = new Color(255, 176, 0, 12);
	public static final Color SHADOW = Color.BLACK;
	public static final Color CHAT_PREFIX = Color.BLACK;
	public static final Color CHAT_PRIMARY = Color.BLACK;
	public static final Color CHAT_SECONDARY = Color.BLACK;
	public static final Color BADGE_TEXT = Color.BLACK;
	public static final Color HEADER_TOP = new Color(47, 47, 47);
	public static final Color HEADER_BOTTOM = new Color(40, 40, 40);
	public static final Color TAB_BACKGROUND = new Color(35, 35, 35);
	public static final Color FOOTER_BACKGROUND = new Color(35, 35, 35);
	public static final Color HAIRLINE = new Color(26, 26, 26);
	public static final Color INPUT_BACKGROUND = new Color(30, 30, 30);
	public static final Color INPUT_BORDER = new Color(61, 61, 61);
	public static final Color CHIP_ACTIVE = new Color(58, 42, 14);
	public static final Color EXPANDED_BORDER = new Color(90, 69, 32);
	public static final Color PRIMARY = Color.WHITE;
	public static final Color BODY = new Color(232, 232, 232);
	public static final Color SECONDARY = new Color(141, 141, 141);
	public static final Color DISABLED = new Color(95, 95, 95);
	public static final Color PROFIT = new Color(91, 210, 99);
	public static final Color PROFIT_BACKGROUND = new Color(28, 42, 29);
	public static final Color PROFIT_BORDER = new Color(44, 74, 46);
	public static final Color LOSS = new Color(240, 98, 98);
	public static final Color LOSS_BACKGROUND = new Color(45, 27, 27);
	public static final Color LOSS_BORDER = new Color(77, 42, 42);
	public static final Color WARNING = new Color(240, 176, 64);
	public static final Color WARNING_BACKGROUND = new Color(46, 38, 20);
	public static final Color WARNING_BORDER = new Color(74, 58, 24);
	public static final Color INFO = new Color(141, 182, 232);
	public static final Color DUMP_TEXT = new Color(232, 194, 74);
	public static final Color PUMP_TEXT = new Color(110, 224, 138);
	public static final Color DUMP_PUMP_TEXT = DUMP_TEXT;
	public static final Color DUMP_PUMP_BG = new Color(58, 50, 32);
	public static final Color PUMP_BG = new Color(32, 58, 42);
	public static final Color ALCH_TEXT = new Color(141, 182, 232);
	public static final Color ALCH_BG = new Color(34, 48, 63);
	public static final Color F2P_TEXT = new Color(204, 204, 204);
	public static final Color F2P_BG = new Color(51, 51, 51);
	public static final Color BUY_BG = new Color(28, 42, 29);
	public static final Color SELL_TEXT = new Color(255, 160, 64);
	public static final Color SELL_BG = new Color(46, 36, 22);
	public static final Color ICON_WELL_TOP = new Color(20, 20, 20);
	public static final Color ICON_WELL_BOTTOM = new Color(43, 43, 43);
	public static final Color ICON_WELL_BORDER = new Color(58, 58, 58);
	public static final Color ERROR = new Color(224, 85, 85);
	public static final Color ERROR_BACKGROUND = new Color(45, 27, 27);
	public static final Color PLACEHOLDER = new Color(55, 55, 55);
	public static final Color ROI_BG = new Color(42, 42, 42);
	public static final Color LIVE = PROFIT;
	public static final Color STALE = WARNING;
	public static final Color ERROR_DOT = new Color(224, 85, 85);

	public static final int PANEL_PADDING = 8;
	public static final int CARD_PADDING = 6;
	public static final int CARD_GAP = 6;
	public static final int SMALL_GAP = 4;
	public static final int CARD_HEIGHT = 64;
	public static final int ICON_SIZE = 32;
	public static final int BORDER_WIDTH = 1;
	public static final int PANEL_WIDTH = 225;
	public static final int HEADER_HEIGHT = 28;
	public static final int LOGO_TILE_SIZE = 24;
	public static final int TAB_ICON_SIZE = 18;
	public static final int ICON_WELL_SIZE = 38;
	public static final int SLOT_CARD_HEIGHT = 112;
	public static final int EMPTY_SLOT_HEIGHT = 26;
	public static final int CARD_RADIUS = 5;
	public static final int CONTROL_RADIUS = 4;
	public static final int PILL_RADIUS = 3;

	public final Font titleFont = FontManager.getRunescapeBoldFont();
	public final Font bodyFont = FontManager.getRunescapeFont();
	public final Font smallFont = FontManager.getRunescapeSmallFont();
	public final Font profitFont = FontManager.getRunescapeBoldFont();
	public final Font kpiFont = FontManager.getRunescapeBoldFont();

	public GpPilotTheme()
	{
	}

	Color slotStatusColor(SlotStatus status)
	{
		if (status == null)
		{
			return SECONDARY;
		}
		switch (status.kind)
		{
			case OUTBID:
			case UNDERCUT:
				return LOSS;
			case OVERPAYING:
			case UNDERPRICED:
				return WARNING;
			case COMPLETE:
				return INFO;
			case CANCELLED:
				return SECONDARY;
			case COMPETITIVE:
				return PROFIT;
			default:
				return SECONDARY;
		}
	}

	Color slotOverlayColor(SlotStatus status, boolean isBuy)
	{
		if (status == null || status.kind == SlotStatus.Kind.UNKNOWN
			|| status.kind == SlotStatus.Kind.LOW_ACTIVITY)
		{
			return isBuy ? PROFIT : SELL_TEXT;
		}
		return slotStatusColor(status);
	}
}
