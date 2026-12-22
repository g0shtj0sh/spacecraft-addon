package fr.scaddons.horizon.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.attach.ShipAttachable;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Minecraft retire une entité au joueur tant que le chunk où elle est attend d'être envoyé : en vol rapide, le
 * pilote perd son vaisseau. Un vaisseau et ceux qui sont à bord restent suivis dès que le chunk est dans la vue.
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class SuiviMixin {
    @Shadow @Final private Entity entity;

    @WrapOperation(method = "updatePlayer", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ChunkMap;isChunkTracked(Lnet/minecraft/server/level/ServerPlayer;II)Z"))
    private boolean sc_horizon$garder(ChunkMap carte, ServerPlayer joueur, int x, int z, Operation<Boolean> original) {
        if (original.call(carte, joueur, x, z)) return true;
        return (entity instanceof ShipEntity || entity.getVehicle() instanceof ShipEntity || ShipAttachable.isAttached(entity))
            && joueur.getChunkTrackingView().contains(x, z);
    }
}
