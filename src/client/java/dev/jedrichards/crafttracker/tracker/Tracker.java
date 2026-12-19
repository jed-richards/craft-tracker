package dev.jedrichards.crafttracker.tracker;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.SlotDisplay;

import net.fabricmc.loader.api.FabricLoader;

import dev.jedrichards.crafttracker.recipe.CraftingRecipeInfo;
import dev.jedrichards.crafttracker.recipe.RecipeLookup;

/**
 * Holds what the player is tracking and keeps live inventory counts for the sidebar.
 *
 * <p>Only the item id, which recipe variant, and the target amount are saved, so the
 * choice survives restarts and moving between worlds or servers.
 */
public final class Tracker {
	private static final Logger LOGGER = LoggerFactory.getLogger("crafttracker");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int RESOLVE_RETRY_TICKS = 40;

	/** One sidebar row: an ingredient, the item choices it accepts, and have/need counts. */
	public record Row(Component label, List<ItemStack> options, int have, int need) {
		public boolean satisfied() {
			return this.have >= this.need;
		}
	}

	/** The saved settings, written as JSON in the config folder. */
	private static final class Saved {
		String item;
		int variant;
		int target;
		boolean sidebarVisible = true;
		boolean sidebarRight = false;
		boolean sidebarCompact = false;
	}

	private static Saved saved = new Saved();
	private static CraftingRecipeInfo recipe;
	private static List<Row> rows = List.of();
	private static int retryCooldown;

	private Tracker() {
	}

	// --- What is tracked ---------------------------------------------------------------------

	public static void track(Item item, int variant, int target) {
		saved.item = RecipeLookup.idOf(item);
		saved.variant = variant;
		saved.target = target;
		saved.sidebarVisible = true;
		recipe = null;
		retryCooldown = 0;
		save();
	}

	public static void clear() {
		saved.item = null;
		recipe = null;
		rows = List.of();
		save();
	}

	public static boolean isTracking() {
		return saved.item != null;
	}

	public static boolean isTracking(Item item) {
		return saved.item != null && saved.item.equals(RecipeLookup.idOf(item));
	}

	public static int trackedVariant() {
		return saved.variant;
	}

	public static int trackedTarget() {
		return saved.target;
	}

	public static Optional<CraftingRecipeInfo> recipe() {
		return Optional.ofNullable(recipe);
	}

	public static List<Row> rows() {
		return rows;
	}

	/** How many crafts it takes to reach the target amount. */
	public static int crafts() {
		if (recipe == null) {
			return 0;
		}

		int perCraft = recipe.resultCount();
		return Math.max(1, (saved.target + perCraft - 1) / perCraft);
	}

	public static boolean sidebarVisible() {
		return saved.sidebarVisible;
	}

	/** Right edge of the screen (and right of inventory panels) instead of left. */
	public static boolean sidebarOnRight() {
		return saved.sidebarRight;
	}

	public static void toggleSidebarSide() {
		saved.sidebarRight = !saved.sidebarRight;
		save();
	}

	/** Icons and counts only, without ingredient names. */
	public static boolean sidebarCompact() {
		return saved.sidebarCompact;
	}

	public static void toggleSidebarCompact() {
		saved.sidebarCompact = !saved.sidebarCompact;
		save();
	}

	public static void toggleSidebar() {
		saved.sidebarVisible = !saved.sidebarVisible;
		save();
	}

	// --- Per-tick update ---------------------------------------------------------------------

	/** Drops the cached recipe, e.g. after leaving a world, so it is looked up again. */
	public static void forgetResolvedRecipe() {
		recipe = null;
		rows = List.of();
		retryCooldown = 0;
	}

	public static void tick(Minecraft client) {
		if (saved.item == null || client.player == null || client.level == null) {
			return;
		}

		if (recipe == null) {
			if (retryCooldown-- > 0) {
				return;
			}

			retryCooldown = RESOLVE_RETRY_TICKS;
			resolve(client);

			if (recipe == null) {
				return;
			}
		}

		List<ItemStack> inventory = client.player.getInventory().getNonEquipmentItems();
		int crafts = crafts();
		List<Row> updated = new ArrayList<>();

		for (CraftingRecipeInfo.Need need : recipe.needs()) {
			int have = 0;

			for (ItemStack stack : inventory) {
				if (!stack.isEmpty() && need.ingredient().test(stack)) {
					have += stack.getCount();
				}
			}

			updated.add(new Row(labelFor(need.ingredient()), RecipeLookup.optionsOf(need.ingredient()), have, need.perCraft() * crafts));
		}

		rows = updated;
	}

	private static void resolve(Minecraft client) {
		Optional<Item> item = RecipeLookup.itemById(saved.item);

		if (item.isEmpty()) {
			return;
		}

		List<CraftingRecipeInfo> variants = RecipeLookup.forItem(client, item.get());

		if (variants.isEmpty()) {
			return;
		}

		recipe = variants.get(Math.min(Math.max(saved.variant, 0), variants.size() - 1));

		if (saved.target < 1) {
			saved.target = recipe.resultCount();
		}
	}

	// --- Labels ------------------------------------------------------------------------------

	/** "Oak Planks" for a single item, or "Any Planks" for a tag such as #minecraft:planks. */
	public static Component labelFor(Ingredient ingredient) {
		if (ingredient.display() instanceof SlotDisplay.TagSlotDisplay tagDisplay) {
			Optional<String> tagPath = tagDisplay.tag().unwrapKey().map(key -> key.location().getPath());

			if (tagPath.isPresent()) {
				return Component.translatable("crafttracker.any", prettify(tagPath.get()));
			}
		}

		List<ItemStack> options = RecipeLookup.optionsOf(ingredient);

		if (options.isEmpty()) {
			return Component.literal("?");
		}

		return options.size() == 1
				? options.getFirst().getHoverName()
				: Component.translatable("crafttracker.any", options.getFirst().getHoverName());
	}

	private static String prettify(String path) {
		String last = path.substring(path.lastIndexOf('/') + 1);
		StringBuilder out = new StringBuilder();

		for (String word : last.split("_")) {
			if (word.isEmpty()) {
				continue;
			}

			if (!out.isEmpty()) {
				out.append(' ');
			}

			out.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
		}

		return out.toString();
	}

	// --- Saving ------------------------------------------------------------------------------

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("crafttracker.json");
	}

	public static void load() {
		Path path = file();

		if (!Files.exists(path)) {
			return;
		}

		try (Reader reader = Files.newBufferedReader(path)) {
			Saved loaded = GSON.fromJson(reader, Saved.class);

			if (loaded != null) {
				saved = loaded;
			}
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Couldn't read {}, starting fresh", path, e);
		}
	}

	private static void save() {
		Path path = file();

		try {
			Files.createDirectories(path.getParent());

			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(saved, writer);
			}
		} catch (IOException e) {
			LOGGER.warn("Couldn't save {}", path, e);
		}
	}
}
