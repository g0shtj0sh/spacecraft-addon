package fr.spaceaddition.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.spacecraft.combat.MissileEntity;
import com.spacecraft.combat.TurretTargeting;
import fr.spaceaddition.cloak.CloakBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Un missile guidé perd un vaisseau qui se camoufle, et continue tout droit. */
@Mixin(MissileEntity.class)
abstract class CloakMissilesMixin {
	@ModifyReturnValue(method = "tracks", at = @At("RETURN"))
	private boolean spaceaddition$lose(boolean tracks, TurretTargeting.Target target) {
		return tracks && !(target instanceof TurretTargeting.ShipTarget on ? CloakBlockEntity.hidden(on.ship())
			: target instanceof TurretTargeting.EntityTarget one && CloakBlockEntity.hidden(one.entity()));
	}
}
