package dev.jedrichards.crafttracker.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import dev.jedrichards.crafttracker.recipe.CraftingRecipeInfo;
import dev.jedrichards.crafttracker.recipe.RecipeLookup;
import dev.jedrichards.crafttracker.tracker.Tracker;

/**
 * Search box and item grid on the left, the selected recipe on the right.
 * Clicking an item shows its ingredients; "Track" pins it to the sidebar.
 */
public class RecipeSearchScreen extends Screen {
	private static final int CELL = 18;
	private static final int MARGIN = 10;
	private static final int DETAIL_WIDTH = 170;
	private static final int PANEL = 0xC0101010;
	private static final int ROW_HEIGHT = 18;
	private static final int TOGGLE_WIDTH = 96;
	private static final int SETTING_WIDTH = 90;
	private static final int BOTTOM_STRIP = 26;
	private static final int FILTER_REFRESH_TICKS = 20;
	private static final int GRID_PIXELS = CraftingRecipeInfo.GRID_SIZE * CELL;

	private Map<Item, List<CraftingRecipeInfo>> recipesByItem = Map.of();
	private List<Item> filtered = List.of();
	private boolean fullList;
	private int scrollRow;
	/** Remembered while the game is running, so the filter stays on between openings. */
	private static boolean craftableOnly;
	private int filterRefresh;

	private @Nullable Item selected;
	private int variant;
	private int target;

	private EditBox search;
	private Button prevVariant;
	private Button nextVariant;
	private Button less;
	private Button more;
	private Button trackButton;
	private Button craftableToggle;
	private Button sideButton;
	private Button sizeButton;

	public RecipeSearchScreen() {
		super(Component.translatable("crafttracker.screen.title"));
	}

	@Override
	protected void init() {
		this.recipesByItem = RecipeLookup.byResult(this.minecraft);
		this.fullList = RecipeLookup.hasFullRecipeList(this.minecraft);

		String previousQuery = this.search == null ? "" : this.search.getValue();
		this.search = new EditBox(this.font, MARGIN, MARGIN, this.gridWidth() - TOGGLE_WIDTH - 4, 18, Component.translatable("crafttracker.screen.search"));
		this.search.setHint(Component.translatable("crafttracker.screen.search"));
		this.search.setMaxLength(64);
		this.search.setValue(previousQuery);
		this.search.setResponder(query -> this.applyFilter());
		this.addRenderableWidget(this.search);
		this.setInitialFocus(this.search);

		this.craftableToggle = this.addRenderableWidget(Button.builder(Component.empty(), button -> {
					craftableOnly = !craftableOnly;
					this.applyFilter();
					this.refreshButtons();
				})
				.pos(MARGIN + this.gridWidth() - TOGGLE_WIDTH, MARGIN - 1)
				.size(TOGGLE_WIDTH, 20)
				.build());

		int settingsY = this.height - MARGIN - 20;
		int gridRight = MARGIN + this.gridWidth();
		this.sizeButton = this.addRenderableWidget(Button.builder(Component.empty(), button -> {
					Tracker.toggleSidebarCompact();
					this.refreshButtons();
				})
				.pos(gridRight - SETTING_WIDTH, settingsY)
				.size(SETTING_WIDTH, 20)
				.build());
		this.sideButton = this.addRenderableWidget(Button.builder(Component.empty(), button -> {
					Tracker.toggleSidebarSide();
					this.refreshButtons();
				})
				.pos(gridRight - SETTING_WIDTH * 2 - 4, settingsY)
				.size(SETTING_WIDTH, 20)
				.build());

		int detailX = this.detailX();
		int buttonY = this.height - MARGIN - 20;

		this.trackButton = this.addRenderableWidget(Button.builder(Component.empty(), button -> this.toggleTrack())
				.pos(detailX + 6, buttonY)
				.size(DETAIL_WIDTH - 12, 20)
				.build());
		this.less = this.addRenderableWidget(Button.builder(Component.literal("-"), button -> this.changeTarget(-1))
				.pos(detailX + 6, buttonY - 24)
				.size(20, 20)
				.build());
		this.more = this.addRenderableWidget(Button.builder(Component.literal("+"), button -> this.changeTarget(1))
				.pos(detailX + DETAIL_WIDTH - 26, buttonY - 24)
				.size(20, 20)
				.build());
		this.prevVariant = this.addRenderableWidget(Button.builder(Component.literal("<"), button -> this.changeVariant(-1))
				.pos(detailX + 6, MARGIN + 22)
				.size(16, 16)
				.build());
		this.nextVariant = this.addRenderableWidget(Button.builder(Component.literal(">"), button -> this.changeVariant(1))
				.pos(detailX + DETAIL_WIDTH - 22, MARGIN + 22)
				.size(16, 16)
				.build());

		// Open on whatever is already tracked, so it's easy to adjust or untrack.
		if (this.selected == null && Tracker.isTracking()) {
			Tracker.recipe().ifPresent(recipe -> {
				this.selected = recipe.result().getItem();
				this.variant = Tracker.trackedVariant();
				this.target = Tracker.trackedTarget();
			});
		}

		this.applyFilter();
		this.refreshButtons();
	}

	// --- Layout ------------------------------------------------------------------------------

	private int detailX() {
		return this.width - MARGIN - DETAIL_WIDTH;
	}

	private int gridWidth() {
		return Math.max(CELL * 4, this.detailX() - MARGIN * 2);
	}

	private int gridTop() {
		return MARGIN + 24;
	}

	private int columns() {
		return Math.max(1, this.gridWidth() / CELL);
	}

	private int visibleRows() {
		// Leave a strip under the grid for the item count and the sidebar settings buttons.
		return Math.max(1, (this.height - this.gridTop() - MARGIN - BOTTOM_STRIP) / CELL);
	}

	private int maxScroll() {
		int totalRows = (this.filtered.size() + this.columns() - 1) / this.columns();
		return Math.max(0, totalRows - this.visibleRows());
	}

	// --- State changes -----------------------------------------------------------------------

	private void applyFilter() {
		String query = this.search.getValue().trim().toLowerCase(Locale.ROOT);
		List<Item> matches = new ArrayList<>();
		StackedItemContents inventory = craftableOnly ? this.inventoryContents() : null;

		for (Map.Entry<Item, List<CraftingRecipeInfo>> entry : this.recipesByItem.entrySet()) {
			String name = entry.getValue().getFirst().result().getHoverName().getString().toLowerCase(Locale.ROOT);
			boolean nameMatches = query.isEmpty() || name.contains(query) || RecipeLookup.idOf(entry.getKey()).contains(query);

			if (nameMatches && (inventory == null || canCraftAny(inventory, entry.getValue()))) {
				matches.add(entry.getKey());
			}
		}

		this.filtered = matches;
		this.scrollRow = Math.min(this.scrollRow, this.maxScroll());
	}

	/** Snapshot of the inventory in the form vanilla's recipe book uses to check what's craftable. */
	private StackedItemContents inventoryContents() {
		StackedItemContents contents = new StackedItemContents();

		if (this.minecraft.player != null) {
			this.minecraft.player.getInventory().fillStackedContents(contents);
		}

		return contents;
	}

	/** True if any recipe for this item can be filled right now, items shared between slots counted properly. */
	private static boolean canCraftAny(StackedItemContents inventory, List<CraftingRecipeInfo> variants) {
		for (CraftingRecipeInfo recipe : variants) {
			if (inventory.canCraft(recipe.ingredients(), null)) {
				return true;
			}
		}

		return false;
	}

	@Override
	public void tick() {
		super.tick();

		// Inventory can change while this screen is open (items picked up), so keep the filter current.
		if (craftableOnly && ++this.filterRefresh >= FILTER_REFRESH_TICKS) {
			this.filterRefresh = 0;
			this.applyFilter();
		}
	}

	private List<CraftingRecipeInfo> variants() {
		return this.selected == null ? List.of() : this.recipesByItem.getOrDefault(this.selected, List.of());
	}

	private @Nullable CraftingRecipeInfo current() {
		List<CraftingRecipeInfo> variants = this.variants();
		return variants.isEmpty() ? null : variants.get(Math.floorMod(this.variant, variants.size()));
	}

	private void select(Item item) {
		this.selected = item;

		if (Tracker.isTracking(item)) {
			this.variant = Tracker.trackedVariant();
			this.target = Tracker.trackedTarget();
		} else {
			this.variant = 0;
			CraftingRecipeInfo recipe = this.current();
			this.target = recipe == null ? 1 : recipe.resultCount();
		}

		this.refreshButtons();
	}

	private void changeVariant(int delta) {
		List<CraftingRecipeInfo> variants = this.variants();

		if (variants.size() > 1) {
			this.variant = Math.floorMod(this.variant + delta, variants.size());
			CraftingRecipeInfo recipe = this.current();
			// Keep the same number of crafts' worth when the output count differs between variants.
			this.target = Math.max(recipe.resultCount(), this.target);
		}

		this.refreshButtons();
	}

	private void changeTarget(int direction) {
		CraftingRecipeInfo recipe = this.current();

		if (recipe == null) {
			return;
		}

		int step = recipe.resultCount() * (this.minecraft.hasShiftDown() ? 8 : 1);
		this.target = Math.max(recipe.resultCount(), Math.min(64 * 27, this.target + direction * step));

		if (Tracker.isTracking(this.selected)) {
			Tracker.track(this.selected, Math.floorMod(this.variant, this.variants().size()), this.target);
		}

		this.refreshButtons();
	}

	private void toggleTrack() {
		if (this.selected == null || this.current() == null) {
			return;
		}

		if (Tracker.isTracking(this.selected) && Tracker.trackedVariant() == Math.floorMod(this.variant, this.variants().size())) {
			Tracker.clear();
		} else {
			Tracker.track(this.selected, Math.floorMod(this.variant, this.variants().size()), this.target);
		}

		this.refreshButtons();
	}

	private boolean selectedIsTracked() {
		return this.selected != null
				&& Tracker.isTracking(this.selected)
				&& !this.variants().isEmpty()
				&& Tracker.trackedVariant() == Math.floorMod(this.variant, this.variants().size());
	}

	private void refreshButtons() {
		boolean hasRecipe = this.current() != null;
		boolean multiple = this.variants().size() > 1;

		this.trackButton.setVisible(hasRecipe);
		this.less.setVisible(hasRecipe);
		this.more.setVisible(hasRecipe);
		this.prevVariant.setVisible(multiple);
		this.nextVariant.setVisible(multiple);
		this.sideButton.setMessage(Component.translatable(Tracker.sidebarOnRight() ? "crafttracker.screen.side_right" : "crafttracker.screen.side_left"));
		this.sizeButton.setMessage(Component.translatable(Tracker.sidebarCompact() ? "crafttracker.screen.size_compact" : "crafttracker.screen.size_full"));
		this.craftableToggle.setMessage(Component.translatable(craftableOnly ? "crafttracker.screen.craftable_on" : "crafttracker.screen.craftable_off"));
		this.trackButton.setMessage(Component.translatable(this.selectedIsTracked() ? "crafttracker.screen.untrack" : "crafttracker.screen.track"));
	}

	// --- Input -------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// Check the grid first; it isn't a widget, so the default handler doesn't know about it.
		Item item = this.itemAt(event.x(), event.y());

		if (item != null && event.isLeftMouse()) {
			this.select(item);

			if (doubleClick && !this.selectedIsTracked()) {
				this.toggleTrack();
			}

			return true;
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (x < this.detailX() - MARGIN) {
			this.scrollRow = Math.max(0, Math.min(this.maxScroll(), this.scrollRow - (int) Math.signum(scrollY)));
			return true;
		}

		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	private @Nullable Item itemAt(double mouseX, double mouseY) {
		int left = MARGIN;
		int top = this.gridTop();

		if (mouseX < left || mouseY < top) {
			return null;
		}

		int column = (int) ((mouseX - left) / CELL);
		int row = (int) ((mouseY - top) / CELL);

		if (column >= this.columns() || row >= this.visibleRows()) {
			return null;
		}

		int index = (this.scrollRow + row) * this.columns() + column;
		return index < this.filtered.size() ? this.filtered.get(index) : null;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// --- Drawing -----------------------------------------------------------------------------

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		// The game already drew the blurred background before calling this.
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();

		this.drawGrid(graphics, mouseX, mouseY);
		this.drawDetails(graphics, mouseX, mouseY);

		super.extractRenderState(graphics);

		Item hovered = this.itemAt(mouseX, mouseY);

		if (hovered != null) {
			graphics.setTooltipForNextFrame(this.font, this.recipesByItem.get(hovered).getFirst().result(), mouseX, mouseY);
		}
	}

	private void drawGrid(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int top = this.gridTop();
		int columns = this.columns();
		int rows = this.visibleRows();

		graphics.fill(MARGIN - 2, top - 2, MARGIN + columns * CELL + 2, top + rows * CELL + 2, PANEL);

		for (int row = 0; row < rows; row++) {
			for (int column = 0; column < columns; column++) {
				int index = (this.scrollRow + row) * columns + column;

				if (index >= this.filtered.size()) {
					break;
				}

				Item item = this.filtered.get(index);
				int x = MARGIN + column * CELL;
				int y = top + row * CELL;

				if (item == this.selected) {
					graphics.fill(x, y, x + CELL, y + CELL, 0x8055AA55);
				} else if (mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL) {
					graphics.fill(x, y, x + CELL, y + CELL, 0x50FFFFFF);
				}

				graphics.item(this.recipesByItem.get(item).getFirst().result(), x + 1, y + 1);
			}
		}

		Component status = craftableOnly
				? Component.translatable("crafttracker.screen.craftable_count", this.filtered.size())
				: this.fullList
						? Component.translatable("crafttracker.screen.count", this.filtered.size())
						: Component.translatable("crafttracker.screen.unlocked_only", this.filtered.size());
		graphics.text(this.font, status, MARGIN, this.height - MARGIN - 14, TrackerHud.GRAY);
	}

	/** A 3x3 grid of slots, an arrow, and the result, like the crafting table. */
	private void drawRecipeGrid(GuiGraphicsExtractor graphics, CraftingRecipeInfo recipe, int x, int y, int mouseX, int mouseY) {
		int size = CraftingRecipeInfo.GRID_SIZE;
		ItemStack hovered = ItemStack.EMPTY;

		for (int row = 0; row < size; row++) {
			for (int column = 0; column < size; column++) {
				int slotX = x + column * CELL;
				int slotY = y + row * CELL;
				drawSlot(graphics, slotX, slotY);

				ItemStack stack = TrackerHud.cycle(recipe.grid().get(row * size + column));

				if (!stack.isEmpty()) {
					graphics.item(stack, slotX + 1, slotY + 1);

					if (isOver(mouseX, mouseY, slotX, slotY)) {
						hovered = stack;
					}
				}
			}
		}

		int arrowX = x + GRID_PIXELS + 8;
		int middleY = y + GRID_PIXELS / 2;
		graphics.text(this.font, "→", arrowX, middleY - 4, TrackerHud.WHITE);

		int resultX = arrowX + 16;
		drawSlot(graphics, resultX, middleY - CELL / 2);
		graphics.item(recipe.result(), resultX + 1, middleY - CELL / 2 + 1);
		graphics.itemDecorations(this.font, recipe.result(), resultX + 1, middleY - CELL / 2 + 1);

		if (isOver(mouseX, mouseY, resultX, middleY - CELL / 2)) {
			hovered = recipe.result();
		}

		if (recipe.shapeless()) {
			graphics.text(this.font, Component.translatable("crafttracker.screen.shapeless"), arrowX, y + GRID_PIXELS - 8, TrackerHud.GRAY);
		}

		if (!hovered.isEmpty()) {
			graphics.setTooltipForNextFrame(this.font, hovered, mouseX, mouseY);
		}
	}

	private static void drawSlot(GuiGraphicsExtractor graphics, int x, int y) {
		// Same look as a vanilla inventory slot: dark top-left edge, light bottom-right edge, gray middle.
		graphics.fill(x, y, x + CELL, y + CELL, 0xFF373737);
		graphics.fill(x + 1, y + 1, x + CELL, y + CELL, 0xFFFFFFFF);
		graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, 0xFF8B8B8B);
	}

	private static boolean isOver(int mouseX, int mouseY, int x, int y) {
		return mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL;
	}

	private void drawDetails(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int left = this.detailX();
		int right = left + DETAIL_WIDTH;
		graphics.fill(left, MARGIN, right, this.height - MARGIN, PANEL);

		CraftingRecipeInfo recipe = this.current();

		if (recipe == null) {
			graphics.centeredText(this.font, Component.translatable("crafttracker.screen.pick"), left + DETAIL_WIDTH / 2, this.height / 2, TrackerHud.GRAY);
			return;
		}

		// Title row.
		graphics.item(recipe.result(), left + 6, MARGIN + 4);
		String name = this.font.plainSubstrByWidth(recipe.result().getHoverName().getString(), DETAIL_WIDTH - 32);
		graphics.text(this.font, name, left + 26, MARGIN + 8, TrackerHud.YELLOW);

		// Variant switcher.
		List<CraftingRecipeInfo> variants = this.variants();

		if (variants.size() > 1) {
			Component which = Component.translatable("crafttracker.screen.variant", Math.floorMod(this.variant, variants.size()) + 1, variants.size());
			graphics.centeredText(this.font, which, left + DETAIL_WIDTH / 2, MARGIN + 26, TrackerHud.WHITE);
		}

		// The crafting grid, laid out like the crafting table.
		this.drawRecipeGrid(graphics, recipe, left + 6, MARGIN + 44, mouseX, mouseY);

		// Ingredients, with how many you have right now.
		int crafts = Math.max(1, (this.target + recipe.resultCount() - 1) / recipe.resultCount());
		int y = MARGIN + 44 + GRID_PIXELS + 8;
		List<ItemStack> inventory = this.minecraft.player == null ? List.of() : this.minecraft.player.getInventory().getNonEquipmentItems();

		for (CraftingRecipeInfo.Need need : recipe.needs()) {
			if (y > this.height - MARGIN - 70) {
				break;
			}

			int required = need.perCraft() * crafts;
			int have = 0;

			for (ItemStack stack : inventory) {
				if (!stack.isEmpty() && need.ingredient().test(stack)) {
					have += stack.getCount();
				}
			}

			ItemStack icon = TrackerHud.cycle(RecipeLookup.optionsOf(need.ingredient()));
			graphics.item(icon, left + 6, y);

			String count = Math.min(have, required) + "/" + required;
			int color = have >= required ? TrackerHud.GREEN : TrackerHud.WHITE;
			int countWidth = this.font.width(count);
			String label = this.font.plainSubstrByWidth(Tracker.labelFor(need.ingredient()).getString(), DETAIL_WIDTH - 36 - countWidth);
			graphics.text(this.font, label, left + 26, y + 4, color);
			graphics.text(this.font, count, right - 6 - countWidth, y + 4, color);

			if (mouseX >= left + 6 && mouseX < left + 22 && mouseY >= y && mouseY < y + 16 && !icon.isEmpty()) {
				graphics.setTooltipForNextFrame(this.font, icon, mouseX, mouseY);
			}

			y += ROW_HEIGHT;
		}

		// Amount row between the - and + buttons.
		Component amount = Component.translatable("crafttracker.screen.amount", this.target, crafts);
		graphics.centeredText(this.font, amount, left + DETAIL_WIDTH / 2, this.height - MARGIN - 38, TrackerHud.WHITE);
	}
}
