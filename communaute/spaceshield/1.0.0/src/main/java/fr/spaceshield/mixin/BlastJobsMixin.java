package fr.spaceshield.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.spacecraft.combat.BlastJobs;
import com.spacecraft.grid.GridContext;
import fr.spaceshield.ShieldGuard;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Les grosses explosions étalées sur plusieurs ticks. Celles qui partent du vaisseau lui-même sont déjà derrière son bouclier. */
@Mixin(BlastJobs.class)
abstract class BlastJobsMixin {
	@ModifyExpressionValue(method = "hitShip", at = @At(value = "INVOKE", target = "Lcom/spacecraft/combat/BlastJobs$Target;own()Z"))
	private static boolean spaceshield$own(boolean own, @Share("own") LocalBooleanRef inside) {
		inside.set(own);
		return own;
	}

	@ModifyExpressionValue(method = "hitShip", at = @At(value = "INVOKE", target = "Lcom/spacecraft/combat/BlastJobs$Target;points()F"))
	private static float spaceshield$shield(float points, @Share("own") LocalBooleanRef inside, @Local GridContext context, @Local(ordinal = 0) BlockPos pos) {
		return inside.get() ? points : ShieldGuard.block(context, pos, points, null, true, null);
	}
}
