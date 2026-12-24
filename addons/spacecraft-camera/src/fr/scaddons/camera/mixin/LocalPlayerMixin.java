package fr.scaddons.camera.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.scaddons.camera.VueLibre;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Le regard envoyé au serveur ; celui du joueur ne change pas. */
@Mixin(value = LocalPlayer.class, priority = 1500)
abstract class LocalPlayerMixin {
    @WrapMethod(method = "sendPosition")
    private void sc_camera$position(Operation<Void> suite) {
        VueLibre.envoyer(suite::call);
    }

    /** Sur une monture ou dans un siège, le jeu envoie le regard seul. */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void sc_camera$regardAssis(ClientPacketListener connexion, Packet<?> paquet, Operation<Void> suite) {
        if (!(paquet instanceof ServerboundMovePlayerPacket.Rot)) {
            suite.call(connexion, paquet);
            return;
        }
        LocalPlayer j = (LocalPlayer) (Object) this;
        VueLibre.envoyer(() -> suite.call(connexion, new ServerboundMovePlayerPacket.Rot(j.getYRot(), j.getXRot(), j.onGround(), j.horizontalCollision)));
    }
}
