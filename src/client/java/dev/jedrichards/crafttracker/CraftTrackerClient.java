package dev.jedrichards.crafttracker;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import dev.jedrichards.crafttracker.tracker.Tracker;
import dev.jedrichards.crafttracker.ui.RecipeSearchScreen;
import dev.jedrichards.crafttracker.ui.TrackerHud;

public class CraftTrackerClient implements ClientModInitializer {
	public static final String MOD_ID = "crafttracker";

	@Override
	public void onInitializeClient() {
		Tracker.load();

		KeyMapping.Category category = KeyMapping.Category.register(id("controls"));
		KeyMapping openSearch = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.crafttracker.search", InputConstants.Type.KEYBOARD, InputConstants.KEY_J, category),
				KeyMappingContext.IN_GAME);
		KeyMapping toggleSidebar = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.crafttracker.toggle_sidebar", InputConstants.Type.KEYBOARD, InputConstants.KEY_H, category),
				KeyMappingContext.IN_GAME);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openSearch.consumeClick()) {
				if (client.player != null) {
					client.gui.setScreen(new RecipeSearchScreen());
				}
			}

			while (toggleSidebar.consumeClick()) {
				Tracker.toggleSidebar();
			}

			Tracker.tick(client);
		});

		// Recipes differ between worlds and servers, so look the tracked one up again on each join.
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> Tracker.forgetResolvedRecipe());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> Tracker.forgetResolvedRecipe());

		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("sidebar"), TrackerHud::extractHud);

		// Also draw the sidebar beside inventory, crafting table, chest... screens.
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
				ScreenEvents.afterExtract(screen).register(TrackerHud::extractBesideScreen));
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
