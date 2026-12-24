package fr.spaceshield.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.combat.BulletSystem;
import fr.spaceshield.ShieldGuard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Une balle arrêtée par le bouclier ne fait pas voler d'éclats de coque : le bouclier a son propre effet. */
@Mixin(BulletSystem.class)
abstract class BulletSystemMixin {
	@Inject(method = "apply", at = @At("HEAD"))
	private void spaceshield$begin(CallbackInfo ci) {
		ShieldGuard.takeStopped();
	}

	@WrapOperation(method = "apply", at = @At(value = "INVOKE", target = "Lcom/spacecraft/combat/BulletSystem;impactEffects(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/phys/Vec3;)V"))
	private void spaceshield$effects(ServerLevel level, Vec3 at, @Nullable BlockState state, Vec3 velocity, Operation<Void> original) {
		if (!ShieldGuard.takeStopped()) {
			original.call(level, at, state, velocity);
		}
	}
}
