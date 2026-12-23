package fr.scaddons.medical.client.suit;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.spacecraft.client.tabs.InventoryTabBar;
import fr.scaddons.medical.client.MedicalClient;
import fr.spacecraftsuit.client.gui.SuitTabs;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sans effet (et sans plantage) si une autre version de Suit change ses onglets : le serveur filtre toujours les tenues. Sur un serveur qui a la salle médicale, plus d'onglet Scaphandre dans l'inventaire : la tenue se choisit au vestiaire. */
@Mixin(value = SuitTabs.class, remap = false)
public abstract class SuitTabsMixin {
    @ModifyExpressionValue(method = "lambda$initialize$0", at = @At(value = "INVOKE", target = "Lcom/spacecraft/client/tabs/InventoryTabs;barOf(Lnet/minecraft/client/gui/screens/Screen;)Lcom/spacecraft/client/tabs/InventoryTabBar;"))
    private static InventoryTabBar sc_medical$sansOnglet(InventoryTabBar barre) {
        return MedicalClient.vestiaireObligatoire() ? null : barre;
    }

    @Inject(method = "addOwnTabs", at = @At("HEAD"), cancellable = true)
    private static void sc_medical$sansBarre(int centre, int ligne, Consumer<AbstractWidget> ajouter, CallbackInfo ci) {
        if (MedicalClient.vestiaireObligatoire()) ci.cancel();
    }
}
