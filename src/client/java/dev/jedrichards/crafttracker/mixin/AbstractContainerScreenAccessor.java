package dev.jedrichards.crafttracker.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Lets us read where an inventory-style screen draws its panel, so the sidebar can sit beside it. */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
	@Accessor("leftPos")
	int crafttracker$getLeftPos();

	@Accessor("topPos")
	int crafttracker$getTopPos();

	@Accessor("imageWidth")
	int crafttracker$getImageWidth();

	@Accessor("imageHeight")
	int crafttracker$getImageHeight();
}
