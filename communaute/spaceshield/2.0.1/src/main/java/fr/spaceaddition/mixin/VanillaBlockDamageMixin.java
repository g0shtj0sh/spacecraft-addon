package fr.spaceaddition.mixin;

import com.spacecraft.combat.Shooter;
import com.spacecraft.combat.VanillaBlockDamage;
import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.cloak.HitWatch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Les mêmes coups, sur les blocs de Minecraft d'un vaisseau. */
@Mixin(VanillaBlockDamage.class)
abstract class VanillaBlockDamageMixin {
	@ModifyVariable(method = "damageShip(Lnet/minecraft/server/level/ServerLevel;Lcom/spacecraft/ship/ShipEntity;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;FLcom/spacecraft/combat/Shooter;Z)V",
		at = @At("HEAD"), argsOnly = true)
	private static float spaceaddition$seen(float points, ServerLevel level, ShipEntity ship, BlockPos pos, BlockState state, float same, Shooter shooter, boolean drops) {
		HitWatch.hit(ship, points, shooter);
		return points;
	}
}
