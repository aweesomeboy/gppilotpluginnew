package com.gppilot.ui;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;

final class GeSlotInfoPlacement
{
	private static final int GAP = 12;
	private static final int MIN_PANEL_WIDTH = 220;

	private GeSlotInfoPlacement()
	{
	}

	static Placement find(Rectangle geBounds, Dimension preferredSize, int canvasWidth, int canvasHeight)
	{
		if (geBounds == null || geBounds.isEmpty() || preferredSize.width <= 0 || preferredSize.height <= 0
			|| canvasWidth <= 0 || canvasHeight <= 0 || preferredSize.height > canvasHeight)
		{
			return null;
		}

		Rectangle frame = geBounds.intersection(new Rectangle(0, 0, canvasWidth, canvasHeight));
		if (frame.isEmpty())
		{
			return null;
		}

		int rightX = frame.x + frame.width + GAP;
		int rightWidth = canvasWidth - rightX;
		int leftWidth = frame.x - GAP;
		if (Math.max(rightWidth, leftWidth) >= preferredSize.width)
		{
			boolean placeRight = rightWidth >= preferredSize.width && rightWidth >= leftWidth;
			int x = placeRight ? rightX : frame.x - GAP - preferredSize.width;
			int y = clamp(frame.y, 0, canvasHeight - preferredSize.height);
			return new Placement(new Point(x, y), new Dimension(preferredSize.width, preferredSize.height));
		}

		int aboveHeight = frame.y - GAP;
		int belowY = frame.y + frame.height + GAP;
		int belowHeight = canvasHeight - belowY;
		if (preferredSize.width <= canvasWidth
			&& Math.max(aboveHeight, belowHeight) >= preferredSize.height)
		{
			boolean placeAbove = aboveHeight >= preferredSize.height && aboveHeight >= belowHeight;
			int y = placeAbove ? frame.y - GAP - preferredSize.height : belowY;
			int x = clamp(frame.x, 0, canvasWidth - preferredSize.width);
			return new Placement(new Point(x, y), new Dimension(preferredSize.width, preferredSize.height));
		}

		int sideWidth = Math.max(rightWidth, leftWidth);
		if (sideWidth < MIN_PANEL_WIDTH)
		{
			return null;
		}

		int width = Math.min(preferredSize.width, sideWidth);
		boolean placeRight = rightWidth >= width && rightWidth >= leftWidth;
		int x = placeRight ? rightX : frame.x - GAP - width;
		int y = clamp(frame.y, 0, canvasHeight - preferredSize.height);
		return new Placement(new Point(x, y), new Dimension(width, preferredSize.height));
	}

	private static int clamp(int value, int min, int max)
	{
		return Math.max(min, Math.min(value, max));
	}

	static final class Placement
	{
		final Point location;
		final Dimension size;

		private Placement(Point location, Dimension size)
		{
			this.location = location;
			this.size = size;
		}

		Rectangle bounds()
		{
			return new Rectangle(location.x, location.y, size.width, size.height);
		}
	}
}
