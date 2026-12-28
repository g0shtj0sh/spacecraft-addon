package fr.spacedeco.mixin;

import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.spacedeco.neon.NeonBlocks;
import fr.spacedeco.trap.TrapBlock;
import fr.spacedeco.trap.TrapBlocks;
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
	private static void spacedeco$declare(CallbackInfo ci) {
		ConstructionDefinitions.Category decoration = ConstructionDefinitions.Category.valueOf("DECORATION");
		for (TrapBlock trap : TrapBlocks.all()) {
			TrapBlocks.recipe(define(trap, decoration, TrapBlocks.buildSeconds(trap.size)), trap.size);
		}
		for (Block neon : NeonBlocks.all()) {
			NeonBlocks.recipe(define(neon, decoration, NeonBlocks.buildSeconds(neon)), neon);
		}
	}
}
