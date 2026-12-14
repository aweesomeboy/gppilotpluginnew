package com.gppilot.ui;

import java.awt.Rectangle;
import net.runelite.api.Point;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class GeSlotHighlightOverlayTest
{
	@Test
	public void targetsHoveredSearchResultAndFallsBackToSelectedItem()
	{
		assertEquals(4151, GeSlotHighlightOverlay.resolveSetupItemId(4151, 995));
		assertEquals(995, GeSlotHighlightOverlay.resolveSetupItemId(-1, 995));
	}

	@Test
	public void resolvesOnlyTheSearchResultUnderThePointer()
	{
		int itemId = GeSlotHighlightOverlay.hoveredSearchResultItemId(new Point(120, 45),
			new int[]{4151, 995}, new Rectangle[]{
				new Rectangle(0, 0, 100, 30),
				new Rectangle(100, 30, 100, 30)
			});

		assertEquals(995, itemId);
		assertEquals(-1, GeSlotHighlightOverlay.hoveredSearchResultItemId(new Point(250, 45),
			new int[]{4151, 995}, new Rectangle[]{
				new Rectangle(0, 0, 100, 30),
				new Rectangle(100, 30, 100, 30)
			}));
	}
}
