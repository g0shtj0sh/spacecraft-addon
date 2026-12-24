package fr.spaceshield.mixin;

import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.spaceshield.ShieldBlocks;
import fr.spaceshield.cloak.CloakBlocks;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ajoute nos blocs à la palette de l'outil de construction de SpaceCraft. */
@Mixin(ConstructionDefinitions.class)
abstract class ConstructionDefinitionsMixin {
	@Shadow
	private static ConstructionDefinitions.Builder define(Block block, ConstructionDefinitions.Category category, float buildSeconds) {
		throw new AssertionError();
	}

	@Inject(method = "declare", at = @At("TAIL"))
	private static void spaceshield$declare(CallbackInfo ci) {
		ShieldBlocks.recipe(define(ShieldBlocks.SHIELD, ConstructionDefinitions.Category.SHIP, ShieldBlocks.BUILD_SECONDS));
		CloakBlocks.recipe(define(CloakBlocks.CLOAK, ConstructionDefinitions.Category.SHIP, CloakBlocks.BUILD_SECONDS));
	}
}
