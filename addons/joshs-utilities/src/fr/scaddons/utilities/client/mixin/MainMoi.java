package fr.scaddons.utilities.client.mixin;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import fr.scaddons.utilities.client.MicroEnMain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
/** Le micro de la Sono dans ma main, en première personne. */
@Mixin(ItemInHandRenderer.class)
public class MainMoi {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack ju$droite(ItemStack s) { return MicroEnMain.main(Minecraft.getInstance().player) == InteractionHand.MAIN_HAND ? MicroEnMain.image() : s; }
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack ju$gauche(ItemStack s) { return MicroEnMain.main(Minecraft.getInstance().player) == InteractionHand.OFF_HAND ? MicroEnMain.image() : s; }
}
