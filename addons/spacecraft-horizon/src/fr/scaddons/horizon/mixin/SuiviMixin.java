package fr.scaddons.horizon.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.attach.ShipAttachable;
import com.llamalad7.mixinextras.sugar.Local;
import fr.scaddons.horizon.ServiceHorizon;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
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
            && (joueur.getChunkTrackingView().contains(x, z) || sc_horizon$marge(joueur) > 0);
    }

    /**
     * Minecraft compte la distance jusqu'au CENTRE : un vaisseau géant disparaîtrait avec sa coque à deux pas. On compte depuis
     * la coque, pour les joueurs qui ont Horizon (les autres gardent la règle de Minecraft).
     */
    @ModifyExpressionValue(method = "updatePlayer", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I"))
    private int sc_horizon$depuisLaCoque(int portee, @Local(argsOnly = true) ServerPlayer joueur) {
        return portee + sc_horizon$marge(joueur);
    }

    @Unique
    private int sc_horizon$marge(ServerPlayer joueur) {
        return entity instanceof ShipEntity v ? ServiceHorizon.margeSuivi(v, joueur) : 0;
    }
}
