package fr.scaddons.creatif.mixin;

import com.spacecraft.content.blockentity.CargoContainerBlockEntity;
import com.spacecraft.content.menu.linked.LinkedContainers;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.MenuConteneurCreatif;
import fr.scaddons.creatif.MenuGrandConteneurCreatif;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Conteneur créatif : son écran ne vide jamais une case (Maj + clic, touches 1 à 9). */
@Mixin(CargoContainerBlockEntity.class)
public abstract class CargoMenuMixin {
    @Inject(method = "createMenu", at = @At("HEAD"), cancellable = true)
    private void sca$menu(int id, Inventory inventaire, Player joueur, CallbackInfoReturnable<AbstractContainerMenu> cir) {
        CargoContainerBlockEntity cargo = (CargoContainerBlockEntity) (Object) this;
        if (!Creatif.is(cargo)) return;
        int rangees = cargo.getContainerSize() / 9;
        AbstractContainerMenu menu = rangees > 6 ? new MenuGrandConteneurCreatif(id, inventaire, cargo) : new MenuConteneurCreatif(id, inventaire, cargo, rangees);
        cir.setReturnValue(LinkedContainers.opened(joueur, cargo, menu)); // garde le panneau des conteneurs reliés
    }
}
