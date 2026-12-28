package fr.scaddons.creatif;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Écran d'un conteneur créatif (0.7.0). Maj + clic et les touches 1 à 9 donnent une COPIE : le coffre ordinaire réduit
 * la pile lui-même, sans passer par removeItem (voir ContainerMixin), et vidait la case.
 * Pour changer une case : cliquer dessus avec un autre objet en main. Pour tout vider : /sccreatif vider.
 */
public final class MenuConteneurCreatif extends ChestMenu {
    private final int cases;

    public MenuConteneurCreatif(int id, Inventory inventaire, Container conteneur, int rangees) {
        super(rangees >= 6 ? MenuType.GENERIC_9x6 : MenuType.GENERIC_9x3, id, inventaire, conteneur, rangees >= 6 ? 6 : 3);
        this.cases = conteneur.getContainerSize();
    }

    /** Le bloc n'est plus créatif (marque enlevée écran ouvert) : l'écran se ferme, sinon il copierait un vrai contenu. */
    @Override
    public boolean stillValid(Player joueur) {
        return super.stillValid(joueur) && (!(getContainer() instanceof BlockEntity be) || Creatif.is(be));
    }

    private boolean duConteneur(int i) {
        return i >= 0 && i < cases;
    }

    @Override
    public ItemStack quickMoveStack(Player joueur, int i) {
        if (!duConteneur(i)) return super.quickMoveStack(joueur, i);
        moveItemStackTo(slots.get(i).getItem().copy(), cases, slots.size(), true);
        return ItemStack.EMPTY; // une seule pile par clic : la case reste pleine, sinon le jeu recommencerait sans fin
    }

    /** Touches 1 à 9 et main secondaire : une copie, seulement si la place est libre. */
    static void copier(Inventory inv, int touche, ItemStack pile) {
        if ((touche >= 0 && touche < 9 || touche == Inventory.SLOT_OFFHAND) && inv.getItem(touche).isEmpty()) inv.setItem(touche, pile.copy());
    }

    @Override
    public void clicked(int i, int touche, ContainerInput geste, Player joueur) {
        if (geste == ContainerInput.SWAP && duConteneur(i)) {
            Slot s = slots.get(i);
            if (s.hasItem()) {
                copier(joueur.getInventory(), touche, s.getItem());
                return;
            }
        }
        super.clicked(i, touche, geste, joueur);
    }
}
