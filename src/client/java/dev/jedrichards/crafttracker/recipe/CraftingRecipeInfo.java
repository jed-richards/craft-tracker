package dev.jedrichards.crafttracker.recipe;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * One crafting-table recipe, reduced to what the mod needs: what it makes and what goes in.
 *
 * @param result      the item (and count) one craft produces
 * @param ingredients one entry per filled grid slot, so duplicates mean "needs more than one"
 */
public record CraftingRecipeInfo(ItemStack result, List<Ingredient> ingredients) {
	/** An ingredient and how many of it a single craft uses. */
	public record Need(Ingredient ingredient, int perCraft) {
	}

	/** Collapses the per-slot list into one {@link Need} per distinct ingredient, keeping grid order. */
	public List<Need> needs() {
		List<Ingredient> distinct = new ArrayList<>();
		List<Integer> counts = new ArrayList<>();

		for (Ingredient ingredient : this.ingredients) {
			int index = distinct.indexOf(ingredient);

			if (index < 0) {
				distinct.add(ingredient);
				counts.add(1);
			} else {
				counts.set(index, counts.get(index) + 1);
			}
		}

		List<Need> needs = new ArrayList<>(distinct.size());

		for (int i = 0; i < distinct.size(); i++) {
			needs.add(new Need(distinct.get(i), counts.get(i)));
		}

		return needs;
	}

	public int resultCount() {
		return Math.max(1, this.result.getCount());
	}
}
