package fr.spaceaddition.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.spacecraft.combat.BlastJobs;
import com.spacecraft.grid.GridContext;
import fr.spaceaddition.cloak.HitWatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Les grosses explosions étalées sur plusieurs ticks. Celles qui partent du vaisseau lui-même ne le montrent pas. */
@Mixin(BlastJobs.class)
abstract class BlastJobsMixin {
	@ModifyExpressionValue(method = "hitShip", at = @At(value = "INVOKE", target = "Lcom/spacecraft/combat/BlastJobs$Target;own()Z"))
	private static boolean spaceaddition$own(boolean own, @Share("own") LocalBooleanRef inside) {
		inside.set(own);
		return own;
	}

	@ModifyExpressionValue(method = "hitShip", at = @At(value = "INVOKE", target = "Lcom/spacecraft/combat/BlastJobs$Target;points()F"))
	private static float spaceaddition$seen(float points, @Share("own") LocalBooleanRef inside, @Local GridContext context) {
		if (!inside.get()) {
			HitWatch.shot(context, points, null, null);
		}
		return points;
	}
}
