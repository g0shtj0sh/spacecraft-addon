package fr.spacebuilder;

import com.spacecraft.grid.GridContext;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Aucun emplacement : les matériaux viennent des conteneurs à côté. Un seul bouton, lancer ou mettre en pause. */
public final class ShipCrafterMenu extends AbstractContainerMenu {
	public static final int TOGGLE = 0;
	private final @Nullable ShipCrafterBlockEntity crafter;
	/** Côté joueur : le dernier état reçu. */
	private CrafterView view = CrafterView.EMPTY;

	public ShipCrafterMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, null);
	}

	public ShipCrafterMenu(int containerId, Inventory inventory, @Nullable ShipCrafterBlockEntity crafter) {
		super(CrafterBlocks.MENU, containerId);
		this.crafter = crafter;
	}

	public @Nullable ShipCrafterBlockEntity crafter() {
		return crafter;
	}

	public CrafterView view() {
		return view;
	}

	public void setView(CrafterView view) {
		this.view = view;
	}

	@Override
	public boolean clickMenuButton(Player player, int id) {
		if (id != TOGGLE || crafter == null) {
			return false;
		}
		crafter.setRunning(!crafter.isRunning());
		return true;
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(Player player) {
		if (crafter == null) {
			return true;
		}
		GridContext context = crafter.gridContext();
		return context != null && !crafter.isRemoved() && context.canInteract(player, crafter.gridPos());
	}
}
