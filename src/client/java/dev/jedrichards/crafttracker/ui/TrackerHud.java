package dev.jedrichards.crafttracker.ui;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import dev.jedrichards.crafttracker.mixin.AbstractContainerScreenAccessor;
import dev.jedrichards.crafttracker.recipe.CraftingRecipeInfo;
import dev.jedrichards.crafttracker.tracker.Tracker;

/**
 * The tracker sidebar. It's drawn in two places:
 * on the in-game HUD (screen edge), and beside the panel of inventory-style screens
 * (player inventory, crafting table, chests, furnaces...), where you actually craft.
 */
public final class TrackerHud {
	static final int GREEN = 0xFF55FF55;
	static final int WHITE = 0xFFFFFFFF;
	static final int GRAY = 0xFFAAAAAA;
	static final int YELLOW = 0xFFFFFF55;
	private static final int BACKGROUND = 0xA0000000;
	private static final int ROW_HEIGHT = 18;
	private static final int PADDING = 4;
	private static final int MAX_LABEL_WIDTH = 110;
	private static final int GAP_TO_PANEL = 4;

	private TrackerHud() {
	}

	/** HUD element: only while no screen is open, since screens get their own copy beside their panel. */
	public static void extractHud(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();

		if (client.gui.screen() != null || !shouldShow(client)) {
			return;
		}

		Layout layout = Layout.measure(client.font);
		draw(graphics, client.font, layout, 0, Math.max(2, graphics.guiHeight() / 2 - layout.height / 2));
	}

	/** Screen hook: put the sidebar just left of an inventory panel, top-aligned with it. */
	public static void extractBesideScreen(Screen screen, GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();

		if (!(screen instanceof AbstractContainerScreen<?>) || !shouldShow(client)) {
			return;
		}

		AbstractContainerScreenAccessor panel = (AbstractContainerScreenAccessor) screen;
		Layout layout = Layout.measure(client.font);

		int left = panel.crafttracker$getLeftPos();
		int right = left + panel.crafttracker$getImageWidth();
		int x;

		if (left - GAP_TO_PANEL >= layout.width) {
			x = left - GAP_TO_PANEL - layout.width;                  // room on the left
		} else if (graphics.guiWidth() - right - GAP_TO_PANEL >= layout.width) {
			x = right + GAP_TO_PANEL;                                // otherwise the right
		} else {
			x = 0;                                                   // tiny window: overlap rather than vanish
		}

		int top = Math.max(2, Math.min(panel.crafttracker$getTopPos(), graphics.guiHeight() - layout.height - 2));
		draw(graphics, client.font, layout, x, top);
	}

	private static boolean shouldShow(Minecraft client) {
		return Tracker.isTracking() && Tracker.sidebarVisible() && client.player != null;
	}

	/** Sizes worked out once per frame so both placements share the same drawing code. */
	private record Layout(Component title, Component footer, boolean ready, int labelWidth, int width, int height) {
		static Layout measure(Font font) {
			if (Tracker.recipe().isEmpty()) {
				Component message = Component.translatable("crafttracker.hud.unavailable");
				return new Layout(message, Component.empty(), false, 0, font.width(message) + PADDING * 2, font.lineHeight + PADDING * 2);
			}

			CraftingRecipeInfo recipe = Tracker.recipe().get();
			List<Tracker.Row> rows = Tracker.rows();
			boolean ready = !rows.isEmpty() && rows.stream().allMatch(Tracker.Row::satisfied);
			Component title = recipe.result().getHoverName().copy().append(" ×" + Tracker.trackedTarget());
			Component footer = ready
					? Component.translatable("crafttracker.hud.ready")
					: Component.translatable("crafttracker.hud.crafts", Tracker.crafts());

			int countWidth = 0;
			int labelWidth = 0;

			for (Tracker.Row row : rows) {
				countWidth = Math.max(countWidth, font.width(countText(row)));
				labelWidth = Math.max(labelWidth, Math.min(MAX_LABEL_WIDTH, font.width(row.label())));
			}

			int rowWidth = 16 + 4 + labelWidth + 8 + countWidth;
			int width = PADDING * 2 + Math.max(rowWidth, Math.max(16 + 4 + font.width(title), font.width(footer)));
			int height = PADDING * 2 + ROW_HEIGHT * (rows.size() + 1) + font.lineHeight + 2;
			return new Layout(title, footer, ready, labelWidth, width, height);
		}
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, Layout layout, int left, int top) {
		int right = left + layout.width;
		graphics.fill(left, top, right, top + layout.height, BACKGROUND);

		if (Tracker.recipe().isEmpty()) {
			graphics.text(font, layout.title, left + PADDING, top + PADDING, GRAY);
			return;
		}

		CraftingRecipeInfo recipe = Tracker.recipe().get();
		int x = left + PADDING;
		int y = top + PADDING;

		// Header: what we're making.
		graphics.item(recipe.result(), x, y);
		graphics.text(font, layout.title, x + 20, y + 4, YELLOW);
		y += ROW_HEIGHT;
		graphics.fill(x, y - 2, right - PADDING, y - 1, 0x40FFFFFF);

		// One row per ingredient.
		for (Tracker.Row row : Tracker.rows()) {
			graphics.item(cycle(row.options()), x, y);

			String label = font.plainSubstrByWidth(row.label().getString(), layout.labelWidth);
			int color = row.satisfied() ? GREEN : WHITE;
			graphics.text(font, label, x + 20, y + 4, color);

			String count = countText(row);
			graphics.text(font, count, right - PADDING - font.width(count), y + 4, color);
			y += ROW_HEIGHT;
		}

		graphics.text(font, layout.footer, x, y + 1, layout.ready ? GREEN : GRAY);
	}

	static String countText(Tracker.Row row) {
		return Math.min(row.have(), row.need()) + "/" + row.need();
	}

	/** For "any planks"-style ingredients, rotate through the accepted items once a second. */
	static ItemStack cycle(List<ItemStack> options) {
		if (options.isEmpty()) {
			return ItemStack.EMPTY;
		}

		return options.get((int) ((Util.getMillis() / 1000) % options.size()));
	}
}
