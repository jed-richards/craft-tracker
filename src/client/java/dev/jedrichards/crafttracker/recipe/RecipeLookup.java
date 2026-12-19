package dev.jedrichards.crafttracker.recipe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

/**
 * Finds crafting recipes on the client.
 *
 * <p>Since 1.21.2 a server no longer sends every recipe to clients. So:
 * <ul>
 *   <li>In singleplayer (and when hosting LAN) we read the built-in server's full recipe list.</li>
 *   <li>On someone else's server we fall back to the player's recipe book, which only holds
 *       recipes the player has unlocked.</li>
 * </ul>
 */
public final class RecipeLookup {
	private RecipeLookup() {
	}

	/** True when every recipe is visible, false when only unlocked recipe-book recipes are. */
	public static boolean hasFullRecipeList(Minecraft client) {
		return client.getSingleplayerServer() != null;
	}

	/** All crafting-table recipes, grouped by the item they make, sorted by item name. */
	public static Map<Item, List<CraftingRecipeInfo>> byResult(Minecraft client) {
		List<CraftingRecipeInfo> all = hasFullRecipeList(client) ? fromServer(client) : fromRecipeBook(client);
		all.sort(Comparator.comparing(r -> r.result().getHoverName().getString().toLowerCase(Locale.ROOT)));

		Map<Item, List<CraftingRecipeInfo>> grouped = new LinkedHashMap<>();

		for (CraftingRecipeInfo recipe : all) {
			grouped.computeIfAbsent(recipe.result().getItem(), item -> new ArrayList<>()).add(recipe);
		}

		return grouped;
	}

	public static List<CraftingRecipeInfo> forItem(Minecraft client, Item item) {
		return byResult(client).getOrDefault(item, List.of());
	}

	public static Optional<Item> itemById(String id) {
		Identifier identifier = Identifier.tryParse(id);
		return identifier == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(identifier);
	}

	public static String idOf(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}

	private static List<CraftingRecipeInfo> fromServer(Minecraft client) {
		IntegratedServer server = client.getSingleplayerServer();
		List<CraftingRecipeInfo> recipes = new ArrayList<>();

		if (server == null || client.level == null) {
			return recipes;
		}

		ContextMap context = SlotDisplayContext.fromLevel(client.level);

		for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
			Recipe<?> recipe = holder.value();

			if (recipe.getType() != RecipeType.CRAFTING || recipe.isSpecial()) {
				continue;
			}

			PlacementInfo placement = recipe.placementInfo();

			if (placement.isImpossibleToPlace()) {
				continue;
			}

			for (RecipeDisplay display : recipe.display()) {
				if (isCraftingDisplay(display)) {
					resultOf(display, context).ifPresent(result -> recipes.add(build(result, placement.ingredients(), display, context)));
					break;
				}
			}
		}

		return recipes;
	}

	private static List<CraftingRecipeInfo> fromRecipeBook(Minecraft client) {
		List<CraftingRecipeInfo> recipes = new ArrayList<>();

		if (client.player == null || client.level == null) {
			return recipes;
		}

		ContextMap context = SlotDisplayContext.fromLevel(client.level);

		for (RecipeCollection collection : client.player.getRecipeBook().getCollections()) {
			for (RecipeDisplayEntry entry : collection.getRecipes()) {
				Optional<List<Ingredient>> requirements = entry.craftingRequirements();

				if (requirements.isEmpty() || !isCraftingDisplay(entry.display())) {
					continue;
				}

				resultOf(entry.display(), context).ifPresent(result -> recipes.add(build(result, requirements.get(), entry.display(), context)));
			}
		}

		return recipes;
	}

	private static CraftingRecipeInfo build(ItemStack result, List<Ingredient> ingredients, RecipeDisplay display, ContextMap context) {
		int size = CraftingRecipeInfo.GRID_SIZE;
		List<List<ItemStack>> grid = new ArrayList<>();

		for (int i = 0; i < size * size; i++) {
			grid.add(List.of());
		}

		if (display instanceof ShapedCraftingRecipeDisplay shaped) {
			// Shaped recipes list their slots row by row for a width x height area; place it top-left.
			for (int row = 0; row < shaped.height(); row++) {
				for (int column = 0; column < shaped.width(); column++) {
					SlotDisplay slot = shaped.ingredients().get(row * shaped.width() + column);
					grid.set(row * size + column, slot.resolveForStacks(context));
				}
			}

			return new CraftingRecipeInfo(result, ingredients, grid, false);
		}

		ShapelessCraftingRecipeDisplay shapeless = (ShapelessCraftingRecipeDisplay) display;
		List<SlotDisplay> slots = shapeless.ingredients();

		for (int i = 0; i < Math.min(slots.size(), grid.size()); i++) {
			grid.set(i, slots.get(i).resolveForStacks(context));
		}

		return new CraftingRecipeInfo(result, ingredients, grid, true);
	}

	private static boolean isCraftingDisplay(RecipeDisplay display) {
		return display instanceof ShapedCraftingRecipeDisplay || display instanceof ShapelessCraftingRecipeDisplay;
	}

	private static Optional<ItemStack> resultOf(RecipeDisplay display, ContextMap context) {
		SlotDisplay resultDisplay = display.result();
		ItemStack stack = resultDisplay.resolveForFirstStack(context);
		return stack.isEmpty() ? Optional.empty() : Optional.of(stack);
	}

	/** Every item an ingredient accepts, as stacks for drawing. */
	@SuppressWarnings("deprecation") // Still the simplest way to list an ingredient's items in 26.4.
	public static List<ItemStack> optionsOf(Ingredient ingredient) {
		return ingredient.items().map(Holder::value).map(ItemStack::new).toList();
	}
}
