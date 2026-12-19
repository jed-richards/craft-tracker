package dev.jedrichards.crafttracker.test;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Drives the mod the way a player would: open search with J, type, pick an item, press Track,
 * then check the sidebar with some ingredients in the inventory. Screenshots land in
 * build/run/clientGameTest/screenshots.
 */
@SuppressWarnings("UnstableApiUsage")
public class CraftTrackerClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(client -> client.options.guiScale().set(2));

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			singleplayer.getConnection().waitForChunksRender();

			// Some, but not all, of what a piston needs: 3 planks of 3, 4 cobblestone of 4, 1 iron of 1, no redstone.
			singleplayer.getServer().runCommand("/give @a minecraft:oak_planks 2");
			singleplayer.getServer().runCommand("/give @a minecraft:birch_planks 1");
			singleplayer.getServer().runCommand("/give @a minecraft:cobblestone 4");
			singleplayer.getServer().runCommand("/give @a minecraft:iron_ingot 1");
			// Let the "advancement made" pop-ups fade so they don't cover the screenshots.
			context.waitTicks(200);

			// Open the search screen and look for pistons.
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitFor(client -> client.gui.screen() != null, 100);
			context.getInput().typeChars("piston");
			context.waitTicks(5);
			context.takeScreenshot("1-search");

			// Click the first item in the grid (gui coords 19, 43 -> window pixels at gui scale 2).
			context.getInput().setCursorPos(19 * 2, 43 * 2);
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(5);
			context.takeScreenshot("2-selected");

			context.clickScreenButton("crafttracker.screen.track");
			context.waitTicks(5);
			context.takeScreenshot("3-tracked");

			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(60);
			context.takeScreenshot("4-sidebar");

			// Get the rest and watch it turn green.
			singleplayer.getServer().runCommand("/give @a minecraft:redstone 1");
			context.waitTicks(10);
			context.takeScreenshot("5-ready");

			// The sidebar also shows beside the inventory (E) and a crafting table's screen.
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(5);
			context.takeScreenshot("6-inventory");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(5);

			// "Craftable now" narrows search to what the inventory can make.
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitFor(client -> client.gui.screen() != null, 100);
			for (int i = 0; i < "piston".length(); i++) {
				context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
			}
			context.clickScreenButton("crafttracker.screen.craftable_off");
			context.waitTicks(5);
			context.takeScreenshot("7-craftable-now");

			// Sidebar settings: move it right and make it compact, check it in-game and in the inventory.
			context.clickScreenButton("crafttracker.screen.side_left");
			context.clickScreenButton("crafttracker.screen.size_full");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(5);
			context.takeScreenshot("8-right-compact");
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(5);
			context.takeScreenshot("9-right-compact-inventory");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(5);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitFor(client -> client.gui.screen() != null, 100);
			context.clickScreenButton("crafttracker.screen.side_right");
			context.clickScreenButton("crafttracker.screen.size_compact");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(5);

			// H hides the sidebar.
			context.getInput().pressKey(InputConstants.KEY_H);
			context.waitTicks(5);
			context.takeScreenshot("10-hidden");
		}
	}
}
