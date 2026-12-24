package fr.spaceshield.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.spacecraft.combat.ShipExplosions;
import com.spacecraft.ship.ShipEntity;
import fr.spaceshield.ShieldGuard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** TNT, creepers et autres explosions de Minecraft contre un vaisseau. */
@Mixin(ShipExplosions.class)
abstract class ShipExplosionsMixin {
	@ModifyExpressionValue(method = "damageShip", at = @At(value = "INVOKE", target = "Lcom/spacecraft/grid/construction/ExplosionDamage;points(DD)F"))
	private static float spaceshield$shield(float points, ServerLevel level, Explosion explosion, ShipEntity ship, Vec3 center) {
		return ShieldGuard.blast(ship, center, points);
	}
}
