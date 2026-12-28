package fr.spaceaddition.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.spacecraft.combat.CrashBlasts;
import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.cloak.HitWatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Les réservoirs, munitions et réacteurs d'un autre vaisseau qui explosent à côté. */
@Mixin(CrashBlasts.class)
abstract class CrashBlastsMixin {
	@ModifyExpressionValue(method = "damageShip", at = @At(value = "INVOKE", target = "Ljava/lang/Float;floatValue()F"))
	private static float spaceaddition$seen(float points, ServerLevel level, ShipEntity ship, boolean own, ShipEntity carrier, Vec3 center) {
		if (!own) {
			HitWatch.hit(ship, points, null);
		}
		return points;
	}
}
