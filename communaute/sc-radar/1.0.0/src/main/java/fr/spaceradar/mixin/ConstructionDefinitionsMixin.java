package fr.spaceradar.mixin;

import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.spaceradar.RadarBlocks;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ajoute le radar à la palette de l'outil de construction de SpaceCraft. */
@Mixin(ConstructionDefinitions.class)
abstract class ConstructionDefinitionsMixin {
	@Shadow
	static ConstructionDefinitions.Builder define(Block block, ConstructionDefinitions.Category category, float buildSeconds) {
		throw new AssertionError();
	}

	@Inject(method = "declare", at = @At("TAIL"))
	private static void spaceradar$declare(CallbackInfo ci) {
		RadarBlocks.recipe(define(RadarBlocks.RADAR, ConstructionDefinitions.Category.UTILITY, RadarBlocks.BUILD_SECONDS));
	}
}
