package fr.scaddons.utilities.mixin;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import fr.scaddons.utilities.Lumieres;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
/** Une machine posée, retirée, abîmée ou soudée : Minecraft ne lit que les états et croirait que rien n'a changé. */
@Mixin(LightEngine.class)
public class LumiereChange {
    @ModifyReturnValue(method = "hasDifferentLightProperties", at = @At("RETURN"))
    private static boolean ju$nous(boolean oui, BlockState a, BlockState b) { return oui || a != b && (a.getBlock() instanceof Lumieres.Lumineux || b.getBlock() instanceof Lumieres.Lumineux); }
}
