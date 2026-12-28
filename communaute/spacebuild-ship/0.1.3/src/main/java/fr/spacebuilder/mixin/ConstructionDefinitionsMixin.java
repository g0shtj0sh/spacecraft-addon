package fr.spacebuilder.mixin;

import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.spacebuilder.CrafterBlocks;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ajoute le Crafteur à la liste des blocs constructibles : il apparaît dans la palette de l'outil de SpaceCraft. */
@Mixin(ConstructionDefinitions.class)
abstract class ConstructionDefinitionsMixin {
	@Shadow
	private static ConstructionDefinitions.Builder define(Block block, ConstructionDefinitions.Category category, float buildSeconds) {
		throw new AssertionError();
	}

	@Inject(method = "declare", at = @At("TAIL"))
	private static void spacebuilder$declare(CallbackInfo ci) {
		CrafterBlocks.recipe(define(CrafterBlocks.CRAFTER, ConstructionDefinitions.Category.PRODUCTION, CrafterBlocks.BUILD_SECONDS));
	}
}
