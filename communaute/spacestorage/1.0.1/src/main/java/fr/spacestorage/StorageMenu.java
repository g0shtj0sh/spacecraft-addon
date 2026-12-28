package fr.spacestorage;

import com.spacecraft.content.menu.SEMenu;
import com.spacecraft.grid.conveyor.ConveyorEndpoint;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * Le menu du stockage central. Les objets restent dans leurs conteneurs : le serveur les compte, envoie au joueur une ligne par
 * objet différent (seulement ce qui a changé), et fait lui-même chaque retrait et chaque dépôt.
 */
public final class StorageMenu extends SEMenu {
	/** Origine de l'inventaire du joueur ; la grille des objets se dessine au-dessus, à la hauteur que permet la fenêtre. */
	public static final int INVENTORY_X = 9, INVENTORY_Y = 14;
	private static final int PER_PACKET = 128;
	private static final ItemStack PROBE = new ItemStack(Items.IRON_INGOT);

	/** Une vraie case de rangement : on y met et on y reprend. L'intérieur des machines (raffinerie, assembleur...) n'en est pas. */
	static boolean stores(ConveyorEndpoint endpoint, int slot) {
		return endpoint.canConveyorExtract(slot) && endpoint.canConveyorInsert(slot, PROBE);
	}

	/** Un objet et ses données (enchantements, nom...), sans sa quantité. */
	private static final class Key {
		final ItemStack stack;
		private final int hash;

		Key(ItemStack stack) {
			this.stack = stack;
			hash = ItemStack.hashItemAndComponents(stack);
		}

		@Override
		public int hashCode() {
			return hash;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Key key && key.hash == hash && ItemStack.isSameItemSameComponents(key.stack, stack);
		}
	}

	private static final class Line {
		final int id;
		final ItemStack stack;
		long count, sent = -1;

		Line(int id, ItemStack stack) {
			this.id = id;
			this.stack = stack;
		}
	}

	private final @Nullable StorageBlockEntity storage;
	private final @Nullable ServerPlayer viewer;
	private final Map<Key, Line> lines = new HashMap<>();
	private final List<Line> byId = new ArrayList<>();
	private StoragePayloads.@Nullable State lastState;
	private int cooldown;

	public StorageMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, null);
	}

	StorageMenu(int containerId, Inventory inventory, @Nullable StorageBlockEntity storage) {
		super(StorageBlocks.MENU, containerId, inventory, storage);
		this.storage = storage;
		viewer = inventory.player instanceof ServerPlayer player ? player : null;
		addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
	}

	// ---------------------------------------------------------------- compter

	@Override
	public void broadcastChanges() {
		super.broadcastChanges();
		if (storage != null && viewer != null && --cooldown <= 0) {
			refresh();
		}
	}

	@Override
	public void sendAllDataToRemote() {
		super.sendAllDataToRemote();
		cooldown = 0;
	}

	private void refresh() {
		for (Line line : byId) {
			line.count = 0;
		}
		int containers = 0, used = 0, slots = 0, seen = 0;
		for (ConveyorEndpoint endpoint : storage.endpoints(viewer)) {
			Container container = endpoint.conveyorInventory();
			boolean stores = false;
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				seen++;
				if (!stores(endpoint, slot)) {
					continue;
				}
				ItemStack stack = container.getItem(slot);
				stores = true;
				slots++;
				if (!stack.isEmpty()) {
					used++;
					line(stack).count += stack.getCount();
				}
			}
			containers += stores ? 1 : 0;
		}
		// Grand réseau : on recompte moins souvent (4 fois par seconde, jusqu'à une fois toutes les 2 secondes).
		cooldown = Math.clamp(seen / 400, 5, 40);
		var state = new StoragePayloads.State(containerId, storage.online(), containers, used, slots);
		if (!state.equals(lastState)) {
			lastState = state;
			ServerPlayNetworking.send(viewer, state);
		}
		List<StoragePayloads.Entry> changed = new ArrayList<>();
		for (Line line : byId) {
			if (line.count != line.sent && !(line.count == 0 && line.sent < 0)) {
				changed.add(new StoragePayloads.Entry(line.id, line.sent < 0 ? line.stack : ItemStack.EMPTY, line.count));
				line.sent = line.count;
				if (changed.size() == PER_PACKET) {
					ServerPlayNetworking.send(viewer, new StoragePayloads.Contents(containerId, changed));
					changed = new ArrayList<>();
				}
			}
		}
		if (!changed.isEmpty()) {
			ServerPlayNetworking.send(viewer, new StoragePayloads.Contents(containerId, changed));
		}
	}

	private Line line(ItemStack stack) {
		Line line = lines.get(new Key(stack));
		if (line == null) {
			ItemStack one = stack.copyWithCount(1);
			line = new Line(byId.size(), one);
			lines.put(new Key(one), line);
			byId.add(line);
		}
		return line;
	}

	// ---------------------------------------------------------------- prendre et ranger

	void act(StoragePayloads.Action action) {
		if (storage == null || viewer == null || viewer.isSpectator() || !stillValid(viewer)) {
			return;
		}
		ItemStack carried = getCarried();
		switch (action.kind()) {
			case StoragePayloads.PUT_ALL -> setCarried(insert(carried));
			case StoragePayloads.PUT_ONE -> {
				if (!carried.isEmpty() && insert(carried.copyWithCount(1)).isEmpty()) {
					carried.shrink(1);
				}
			}
			default -> {
				if (action.id() < 0 || action.id() >= byId.size()) {
					return;
				}
				ItemStack wanted = byId.get(action.id()).stack;
				int stack = wanted.getMaxStackSize();
				if (action.kind() == StoragePayloads.TAKE_TO_INVENTORY) {
					int room = room(wanted, stack);
					ItemStack taken = extract(wanted, room);
					if (!taken.isEmpty()) {
						viewer.getInventory().add(taken);
						// Ne doit pas arriver, la place est vérifiée avant ; mais rien ne doit se perdre.
						ItemStack rest = insert(taken);
						if (!rest.isEmpty()) {
							viewer.drop(rest, false);
						}
					}
				} else if (carried.isEmpty()) {
					int amount = action.kind() == StoragePayloads.TAKE_HALF
						? (int) Math.min(stack, count(wanted) + 1) / 2 : stack;
					setCarried(extract(wanted, Math.max(1, amount)));
				}
			}
		}
		cooldown = 0;
		broadcastChanges();
	}

	/** Combien de ces objets tiennent dans l'inventaire du joueur, au plus {@code max}. */
	private int room(ItemStack wanted, int max) {
		int room = 0;
		for (ItemStack stack : viewer.getInventory().getNonEquipmentItems()) {
			room += stack.isEmpty() ? wanted.getMaxStackSize()
				: ItemStack.isSameItemSameComponents(stack, wanted) ? Math.max(0, stack.getMaxStackSize() - stack.getCount()) : 0;
			if (room >= max) {
				return max;
			}
		}
		return room;
	}

	private long count(ItemStack wanted) {
		long count = 0;
		for (ConveyorEndpoint endpoint : storage.endpoints(viewer)) {
			Container container = endpoint.conveyorInventory();
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				if (stores(endpoint, slot) && ItemStack.isSameItemSameComponents(container.getItem(slot), wanted)) {
					count += container.getItem(slot).getCount();
				}
			}
		}
		return count;
	}

	private ItemStack extract(ItemStack wanted, int amount) {
		int left = amount;
		for (ConveyorEndpoint endpoint : left > 0 ? storage.endpoints(viewer) : List.<ConveyorEndpoint>of()) {
			Container container = endpoint.conveyorInventory();
			boolean changed = false;
			for (int slot = container.getContainerSize() - 1; slot >= 0 && left > 0; slot--) {
				if (stores(endpoint, slot) && ItemStack.isSameItemSameComponents(container.getItem(slot), wanted)) {
					left -= container.removeItem(slot, left).getCount();
					changed = true;
				}
			}
			if (changed) {
				container.setChanged();
			}
			if (left <= 0) {
				break;
			}
		}
		return amount - left <= 0 ? ItemStack.EMPTY : wanted.copyWithCount(amount - left);
	}

	/** Range dans les conteneurs : d'abord sur les piles du même objet, puis dans les cases vides. Rend ce qui n'a pas tenu. */
	private ItemStack insert(ItemStack stack) {
		if (stack.isEmpty()) {
			return ItemStack.EMPTY;
		}
		ItemStack left = stack.copy();
		List<ConveyorEndpoint> endpoints = storage.endpoints(viewer);
		for (int pass = 0; pass < 2; pass++) {
			for (ConveyorEndpoint endpoint : endpoints) {
				Container container = endpoint.conveyorInventory();
				boolean changed = false;
				for (int slot = 0; slot < container.getContainerSize() && !left.isEmpty(); slot++) {
					ItemStack there = container.getItem(slot);
					if (pass == 0 ? !ItemStack.isSameItemSameComponents(there, left) : !there.isEmpty()) {
						continue;
					}
					// Seulement là où on pourra le reprendre : jamais dans l'entrée d'une machine.
					if (!stores(endpoint, slot) || !endpoint.canConveyorInsert(slot, left) || !container.canPlaceItem(slot, left)) {
						continue;
					}
					int moved = Math.min(left.getCount(), container.getMaxStackSize(left) - there.getCount());
					if (moved > 0) {
						container.setItem(slot, left.copyWithCount(there.getCount() + moved));
						left.shrink(moved);
						changed = true;
					}
				}
				if (changed) {
					container.setChanged();
				}
			}
		}
		return left;
	}

	/** Maj+clic dans l'inventaire : l'objet part dans le stockage. Seul le serveur sait ce qui tient. */
	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		if (storage != null && viewer != null) {
			Slot slot = slots.get(index);
			if (slot.hasItem() && slot.mayPickup(player)) {
				int before = slot.getItem().getCount();
				ItemStack rest = insert(slot.getItem());
				if (rest.getCount() != before) {
					slot.setByPlayer(rest);
					cooldown = 0;
				}
			}
		}
		return ItemStack.EMPTY;
	}
}
