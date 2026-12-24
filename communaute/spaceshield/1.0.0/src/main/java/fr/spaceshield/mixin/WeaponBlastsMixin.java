package fr.spaceshield.mixin;

import com.spacecraft.combat.Shooter;
import com.spacecraft.combat.WeaponBlasts;
import com.spacecraft.grid.GridContext;
import com.spacecraft.ship.ShipEntity;
import fr.spaceshield.ShieldGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Balles, missiles et flammes sur les blocs de SpaceCraft. Un coup lié à une chaîne d'explosions est un souffle. */
@Mixin(WeaponBlasts.class)
abstract class WeaponBlastsMixin {
	@ModifyVariable(method = "damage(Lnet/minecraft/server/level/ServerLevel;Lcom/spacecraft/grid/GridContext;Lnet/minecraft/core/BlockPos;FDLcom/spacecraft/combat/Shooter;Lcom/spacecraft/combat/WeaponBlasts$Chain;Lcom/spacecraft/ship/ShipEntity;)Lcom/spacecraft/grid/construction/ConstructionRules$DamageResult;",
		at = @At("HEAD"), argsOnly = true)
	private static float spaceshield$shield(float points, ServerLevel level, GridContext context, BlockPos pos, float same, double salvage, Shooter shooter,
		WeaponBlasts.@Nullable Chain chain, @Nullable ShipEntity origin) {
		return ShieldGuard.block(context, pos, points, shooter, chain != null, origin);
	}
}
