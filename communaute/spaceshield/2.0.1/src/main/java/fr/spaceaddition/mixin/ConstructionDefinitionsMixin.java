package fr.spaceaddition.mixin;

import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.spaceaddition.cloak.CloakBlocks;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ajoute le camouflage à la palette de l'outil de construction de SpaceCraft. */
@Mixin(ConstructionDefinitions.class)
abstract class ConstructionDefinitionsMixin {
	@Shadow
	private static ConstructionDefinitions.Builder define(Block block, ConstructionDefinitions.Category category, float buildSeconds) {
		throw new AssertionError();
	}

	@Inject(method = "declare", at = @At("TAIL"))
	private static void spaceaddition$declare(CallbackInfo ci) {
		CloakBlocks.recipe(define(CloakBlocks.CLOAK, ConstructionDefinitions.Category.SHIP, CloakBlocks.BUILD_SECONDS));
	}
}
