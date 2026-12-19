package dev.jedrichards.crafttracker.ui;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import dev.jedrichards.crafttracker.recipe.CraftingRecipeInfo;
import dev.jedrichards.crafttracker.tracker.Tracker;

/** The toggleable sidebar on the left edge of the screen. */
public final class TrackerHud {
	static final int GREEN = 0xFF55FF55;
	static final int WHITE = 0xFFFFFFFF;
	static final int GRAY = 0xFFAAAAAA;
	static final int YELLOW = 0xFFFFFF55;
	private static final int BACKGROUND = 0xA0000000;
	private static final int ROW_HEIGHT = 18;
	private static final int PADDING = 4;
	private static final int MAX_LABEL_WIDTH = 110;

	private TrackerHud() {
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();

		if (!Tracker.isTracking() || !Tracker.sidebarVisible() || client.player == null) {
			return;
		}

		Font font = client.font;

		if (Tracker.recipe().isEmpty()) {
			Component message = Component.translatable("crafttracker.hud.unavailable");
			int y = graphics.guiHeight() / 2 - 6;
			graphics.fill(0, y - PADDING, font.width(message) + PADDING * 2, y + font.lineHeight + PADDING, BACKGROUND);
			graphics.text(font, message, PADDING, y, GRAY);
			return;
		}

		CraftingRecipeInfo recipe = Tracker.recipe().get();
		List<Tracker.Row> rows = Tracker.rows();
		boolean ready = !rows.isEmpty() && rows.stream().allMatch(Tracker.Row::satisfied);

		Component title = recipe.result().getHoverName().copy().append(" ×" + Tracker.trackedTarget());
		Component footer = ready
				? Component.translatable("crafttracker.hud.ready")
				: Component.translatable("crafttracker.hud.crafts", Tracker.crafts());

		// Work out the panel width from the widest line.
		int countWidth = 0;
		int labelWidth = 0;

		for (Tracker.Row row : rows) {
			countWidth = Math.max(countWidth, font.width(countText(row)));
			labelWidth = Math.max(labelWidth, Math.min(MAX_LABEL_WIDTH, font.width(row.label())));
		}

		int rowWidth = 16 + 4 + labelWidth + 8 + countWidth;
		int width = PADDING * 2 + Math.max(rowWidth, Math.max(16 + 4 + font.width(title), font.width(footer)));
		int height = PADDING * 2 + ROW_HEIGHT * (rows.size() + 1) + font.lineHeight + 2;
		int top = Math.max(2, graphics.guiHeight() / 2 - height / 2);

		graphics.fill(0, top, width, top + height, BACKGROUND);

		// Header: what we're making.
		int y = top + PADDING;
		graphics.item(recipe.result(), PADDING, y);
		graphics.text(font, title, PADDING + 20, y + 4, YELLOW);
		y += ROW_HEIGHT;
		graphics.fill(PADDING, y - 2, width - PADDING, y - 1, 0x40FFFFFF);

		// One row per ingredient.
		for (Tracker.Row row : rows) {
			graphics.item(cycle(row.options()), PADDING, y);

			String label = font.plainSubstrByWidth(row.label().getString(), labelWidth);
			int color = row.satisfied() ? GREEN : WHITE;
			graphics.text(font, label, PADDING + 20, y + 4, color);

			String count = countText(row);
			graphics.text(font, count, width - PADDING - font.width(count), y + 4, color);
			y += ROW_HEIGHT;
		}

		graphics.text(font, footer, PADDING, y + 1, ready ? GREEN : GRAY);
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
