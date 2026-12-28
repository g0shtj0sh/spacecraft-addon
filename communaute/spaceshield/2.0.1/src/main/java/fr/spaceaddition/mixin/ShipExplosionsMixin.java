package fr.spaceaddition.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.spacecraft.combat.ShipExplosions;
import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.cloak.HitWatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** TNT, creepers et autres explosions de Minecraft contre un vaisseau. */
@Mixin(ShipExplosions.class)
abstract class ShipExplosionsMixin {
	@ModifyExpressionValue(method = "damageShip", at = @At(value = "INVOKE", target = "Lcom/spacecraft/grid/construction/ExplosionDamage;points(DD)F"))
	private static float spaceaddition$seen(float points, ServerLevel level, Explosion explosion, ShipEntity ship, Vec3 center) {
		HitWatch.hit(ship, points, null);
		return points;
	}
}
