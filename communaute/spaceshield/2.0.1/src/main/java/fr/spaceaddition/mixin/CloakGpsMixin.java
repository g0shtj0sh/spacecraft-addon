package fr.spaceaddition.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.gps.GpsEntry;
import com.spacecraft.gps.GpsRegistry;
import com.spacecraft.gps.GpsService;
import fr.spaceaddition.cloak.CloakBlockEntity;
import java.util.Collection;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Les antennes d'un vaisseau camouflé disparaissent du GPS des autres. */
@Mixin(GpsService.class)
abstract class CloakGpsMixin {
	@WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lcom/spacecraft/gps/GpsRegistry;entries()Ljava/util/Collection;"))
	private static Collection<GpsEntry> spaceaddition$hide(GpsRegistry registry, Operation<Collection<GpsEntry>> original, @Local(argsOnly = true) ServerPlayer player) {
		return CloakBlockEntity.visible(original.call(registry), player);
	}
}
