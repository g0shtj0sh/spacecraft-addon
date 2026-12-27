package fr.scaddons.utilities.client.mixin;
import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.scaddons.utilities.*;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Palette : nos blocs n'y sont que si le serveur les connaît. */
@Mixin(value = ConstructionDefinitions.class, remap = false)
public class PaletteServeur {
    @Inject(method = "declared", at = @At("RETURN"), cancellable = true)
    private static void ju$serveurSans(CallbackInfoReturnable<List<ConstructionDefinitions.Entry>> r) { if (Minecraft.getInstance().getConnection() == null || ClientPlayNetworking.canSend(ModuleMenu.Geste.TYPE)) return; r.setReturnValue(r.getReturnValue().stream().filter(e -> !Utilities.FICHES.containsKey(e.block())).toList()); }
}
