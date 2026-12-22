package fr.scaddons.creatif.mixin;

import com.spacecraft.content.blockentity.CargoContainerBlockEntity;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.MenuConteneurCreatif;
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
        if (Creatif.is(cargo)) cir.setReturnValue(new MenuConteneurCreatif(id, inventaire, cargo, cargo.getContainerSize() / 9));
    }
}
