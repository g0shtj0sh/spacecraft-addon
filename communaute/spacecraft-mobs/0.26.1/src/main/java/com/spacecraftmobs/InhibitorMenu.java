package com.spacecraftmobs;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

/** Écran de l'inhibiteur : une case d'olivine et un bouton. La réserve est relue avant chaque clic, car elle brûle et plusieurs joueurs peuvent l'ouvrir. */
public final class InhibitorMenu extends AbstractContainerMenu {
	public static final int FUEL_X = 22, FUEL_Y = 34, INVENTORY_X = 20, INVENTORY_Y = 109;
	public static final MenuType<InhibitorMenu> TYPE = Registry.register(BuiltInRegistries.MENU, SpaceCraftMobs.id("inhibitor"),
			new MenuType<>((id, inventory) -> new InhibitorMenu(id, inventory, null, player -> true, false), FeatureFlags.VANILLA_SET));

	private final @Nullable InhibitorTank tank;
	private final Predicate<Player> valid;
	private final DataSlot lit = addDataSlot(DataSlot.standalone());
	private final DataSlot seconds = addDataSlot(DataSlot.standalone());
	private final DataSlot room = addDataSlot(DataSlot.standalone());
	private final DataSlot aboard = addDataSlot(DataSlot.standalone());
	private final SimpleContainer content = new SimpleContainer(1) {
		@Override
		public void setChanged() {
			super.setChanged();

			if (tank != null)
				tank.store(getItem(0).getCount(), tank.burn());
		}
	};

	private InhibitorMenu(int id, Inventory inventory, @Nullable InhibitorTank tank, Predicate<Player> valid, boolean aboard) {
		super(TYPE, id);
		this.tank = tank;
		this.valid = valid;
		this.room.set(InhibitorTank.MAX);
		this.aboard.set(aboard ? 1 : 0);
		addSlot(new Slot(content, 0, FUEL_X, FUEL_Y) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return stack.is(Olivine.RAW);
			}

			@Override
			public int getMaxStackSize() {
				return room.get();
			}
		});
		addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
		read();
	}

	static void initialize() {
	}

	public static void open(Player player, InhibitorTank tank, Predicate<Player> valid, boolean aboard) {
		player.openMenu(new SimpleMenuProvider((id, inventory, user) -> new InhibitorMenu(id, inventory, tank, valid, aboard), Olivine.INHIBITOR.getName()));
	}

	public boolean lit() {
		return lit.get() != 0;
	}

	/** Protection restante, en secondes. */
	public int seconds() {
		return seconds.get();
	}

	public boolean aboard() {
		return aboard.get() != 0;
	}

	private void read() {
		if (tank == null)
			return;

		if (content.getItem(0).getCount() != tank.fuel())
			content.getItems().set(0, tank.fuel() > 0 ? new ItemStack(Olivine.RAW, tank.fuel()) : ItemStack.EMPTY);

		lit.set(tank.lit() ? 1 : 0);
		seconds.set(tank.seconds());
		room.set(tank.room());
	}

	@Override
	public void broadcastChanges() {
		read();
		super.broadcastChanges();
	}

	@Override
	public void clicked(int slot, int button, ContainerInput input, Player player) {
		// Bloc cassé dans le même tick : ses cristaux sont déjà tombés.
		if (tank != null && !valid.test(player))
			return;

		read();
		super.clicked(slot, button, input, player);
	}

	@Override
	public boolean clickMenuButton(Player player, int button) {
		if (tank == null || button != 0 || !valid.test(player))
			return false;

		tank.toggle();
		read();
		return true;
	}

	/** Maj + clic : l'olivine va dans l'inhibiteur, et en revient. */
	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);

		if (!slot.hasItem())
			return ItemStack.EMPTY;

		ItemStack stack = slot.getItem(), before = stack.copy();
		boolean moved = index == 0 ? moveItemStackTo(stack, 1, 37, true)
				: stack.is(Olivine.RAW) && moveItemStackTo(stack, 0, 1, false) || (index < 28 ? moveItemStackTo(stack, 28, 37, false) : moveItemStackTo(stack, 1, 28, false));

		if (!moved)
			return ItemStack.EMPTY;

		if (stack.isEmpty())
			slot.setByPlayer(ItemStack.EMPTY);
		else
			slot.setChanged();

		return before;
	}

	@Override
	public boolean stillValid(Player player) {
		return valid.test(player);
	}
}
