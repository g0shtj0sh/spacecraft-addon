package fr.scaddons.creatif.client.mixin;

import fr.scaddons.creatif.Creatif;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bâton à vaisseaux tenu à bout de bras, dans le sens du regard. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void sca$bras(AvatarRenderState etat, CallbackInfo ci) {
        ItemStack objet = etat.getMainHandItemStack();
        if (!objet.is(Items.STICK) || etat.isFallFlying || etat.swimAmount > 0.0F || !Creatif.estBaton(objet)) return;
        HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
        ModelPart bras = etat.mainArm == HumanoidArm.RIGHT ? m.rightArm : m.leftArm;
        bras.xRot = (float) Math.toRadians(etat.xRot - 68.0F);
        bras.yRot = (float) Math.toRadians(etat.yRot);
        bras.zRot = 0.0F;
    }
}
