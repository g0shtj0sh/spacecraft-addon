package fr.scaddons.creatif.mixin;

import com.spacecraft.content.blockentity.CargoContainerBlockEntity;
import com.spacecraft.content.blockentity.SEContainerBlockEntity;
import fr.scaddons.creatif.Creatif;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Conteneur créatif : ce qu'on en retire (convoyeurs, soudeuses, tourelles, joueur) ne diminue jamais. */
@Mixin(SEContainerBlockEntity.class)
public abstract class ContainerMixin {
    @Shadow protected NonNullList<ItemStack> items;

    @Inject(method = "removeItem", at = @At("HEAD"), cancellable = true)
    private void sca$remove(int slot, int count, CallbackInfoReturnable<ItemStack> cir) {
        Object self = this;
        if (!(self instanceof CargoContainerBlockEntity) || !Creatif.is((BlockEntity) self)) return;
        if (slot < 0 || slot >= items.size()) return;
        ItemStack s = items.get(slot);
        cir.setReturnValue(s.isEmpty() || count <= 0 ? ItemStack.EMPTY : s.copyWithCount(Math.min(count, s.getCount())));
    }
}
