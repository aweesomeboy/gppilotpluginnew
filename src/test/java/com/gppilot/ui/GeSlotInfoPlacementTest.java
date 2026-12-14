package com.gppilot.ui;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import org.junit.Test;
import static org.junit.Assert.*;

public class GeSlotInfoPlacementTest
{
	@Test
	public void placesFullSizePanelBesideExchangeWhenThereIsRoom()
	{
		Rectangle ge = new Rectangle(400, 150, 500, 350);

		GeSlotInfoPlacement.Placement placement = GeSlotInfoPlacement.find(ge,
			new Dimension(360, 240), 1600, 900);

		assertEquals(new Point(912, 150), placement.location);
		assertSafePlacement(placement, ge, 1600, 900);
	}

	@Test
	public void usesAvailableWidthBesideExchangeWhenCanvasIsNarrow()
	{
		Rectangle ge = new Rectangle(300, 100, 500, 450);

		GeSlotInfoPlacement.Placement placement = GeSlotInfoPlacement.find(ge,
			new Dimension(360, 280), 1000, 600);

		assertEquals(288, placement.size.width);
		assertEquals(new Point(0, 100), placement.location);
		assertSafePlacement(placement, ge, 1000, 600);
	}

	@Test
	public void usesSpaceBelowExchangeWhenNeitherSideFits()
	{
		Rectangle ge = new Rectangle(260, 200, 480, 250);

		GeSlotInfoPlacement.Placement placement = GeSlotInfoPlacement.find(ge,
			new Dimension(360, 300), 1000, 800);

		assertEquals(new Point(260, 462), placement.location);
		assertSafePlacement(placement, ge, 1000, 800);
	}

	@Test
	public void hidesPanelWhenNoNonOverlappingSpaceIsAvailable()
	{
		Rectangle ge = new Rectangle(100, 100, 600, 400);

		assertNull(GeSlotInfoPlacement.find(ge, new Dimension(360, 300), 800, 600));
	}

	private static void assertSafePlacement(GeSlotInfoPlacement.Placement placement, Rectangle ge,
		int canvasWidth, int canvasHeight)
	{
		assertNotNull(placement);
		Rectangle bounds = placement.bounds();
		assertFalse(bounds.intersects(ge));
		assertTrue(bounds.x >= 0);
		assertTrue(bounds.y >= 0);
		assertTrue(bounds.x + bounds.width <= canvasWidth);
		assertTrue(bounds.y + bounds.height <= canvasHeight);
	}
}
