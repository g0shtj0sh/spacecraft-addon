package fr.spaceaddition.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.space.slice.ghost.SliceGhostService;
import fr.spaceaddition.cloak.CloakBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Un vaisseau camouflé n'est pas montré non plus aux joueurs de la tranche d'espace voisine, ni ceux qui sont à bord. */
@Mixin(SliceGhostService.class)
abstract class CloakGhostsMixin {
	@WrapOperation(method = "select", at = @At(value = "INVOKE", target = "Lcom/spacecraft/ship/ShipEntity;broadcastToPlayer(Lnet/minecraft/server/level/ServerPlayer;)Z"))
	private static boolean spaceaddition$ship(ShipEntity ship, ServerPlayer player, Operation<Boolean> original) {
		return original.call(ship, player) && !CloakBlockEntity.hidden(ship);
	}

	@WrapOperation(method = "visibleTo", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isInvisible()Z"))
	private static boolean spaceaddition$crew(ServerPlayer subject, Operation<Boolean> original) {
		return original.call(subject) || CloakBlockEntity.hidden(subject);
	}
}
