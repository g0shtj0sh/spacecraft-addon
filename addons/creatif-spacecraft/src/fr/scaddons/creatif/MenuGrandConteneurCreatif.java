package fr.scaddons.creatif;

import com.spacecraft.content.blockentity.CargoContainerBlockEntity;
import com.spacecraft.content.menu.LargeCargoMenu;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/** Écran du grand conteneur créatif à la vraie taille (SpaceCraft 0.4.0, 729 cases) : mêmes règles que {@link MenuConteneurCreatif}. */
public final class MenuGrandConteneurCreatif extends LargeCargoMenu {
    private final CargoContainerBlockEntity cargo;

    public MenuGrandConteneurCreatif(int id, Inventory inventaire, CargoContainerBlockEntity cargo) {
        super(id, inventaire, cargo);
        this.cargo = cargo;
    }

    @Override
    public boolean stillValid(Player joueur) {
        return super.stillValid(joueur) && Creatif.is(cargo);
    }

    @Override
    public ItemStack quickMoveStack(Player joueur, int i) {
        if (i < 0 || i >= CARGO_SLOTS) return super.quickMoveStack(joueur, i);
        moveItemStackTo(slots.get(i).getItem().copy(), CARGO_SLOTS, slots.size(), true);
        return ItemStack.EMPTY;
    }

    @Override
    public void clicked(int i, int touche, ContainerInput geste, Player joueur) {
        if (geste == ContainerInput.SWAP && i >= 0 && i < CARGO_SLOTS && slots.get(i).hasItem()) {
            MenuConteneurCreatif.copier(joueur.getInventory(), touche, slots.get(i).getItem());
            return;
        }
        super.clicked(i, touche, geste, joueur);
    }
}
