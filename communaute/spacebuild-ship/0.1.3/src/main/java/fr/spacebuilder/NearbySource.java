package fr.spacebuilder;

import com.spacecraft.access.AccessRules;
import com.spacecraft.access.BlockOwner;
import com.spacecraft.content.blockentity.CargoContainerBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ComponentSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import org.jspecify.annotations.Nullable;

/** Les matériaux pris dans les conteneurs collés au Crafteur : cargo de SpaceCraft, coffre, tonneau… */
final class NearbySource implements ComponentSource {
	private final GridContext context;
	private final BlockPos home;
	private final List<Container> containers = new ArrayList<>();
	private final List<Item> returned = new ArrayList<>();

	NearbySource(GridContext context, BlockPos home, Set<BlockPos> around, @Nullable BlockOwner owner) {
		this.context = context;
		this.home = home;
		for (BlockPos pos : around) {
			BlockEntity blockEntity = context.getBlockEntity(pos);
			if (!(blockEntity instanceof CargoContainerBlockEntity) && !(blockEntity instanceof RandomizableContainerBlockEntity)) {
				continue;
			}
			// Jamais dans le coffre d'un joueur qui n'est pas du même équipage.
			if (AccessRules.ownersAllied(context.level(), owner, AccessRules.ownerOf(context, blockEntity))) {
				containers.add((Container) blockEntity);
			}
		}
	}

	boolean isEmpty() {
		return containers.isEmpty();
	}

	Map<Item, Integer> count() {
		Map<Item, Integer> counts = new HashMap<>();
		for (Container container : containers) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				ItemStack stack = container.getItem(slot);
				if (!stack.isEmpty()) {
					counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
				}
			}
		}
		return counts;
	}

	@Override
	public boolean tryTake(Item item) {
		for (Container container : containers) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				if (container.getItem(slot).is(item)) {
					container.removeItem(slot, 1);
					container.setChanged();
					return true;
				}
			}
		}
		return false;
	}

	@Override
	public boolean canAccept(Item item) {
		return true;
	}

	/** Une pose ratée rend sa pièce. */
	@Override
	public void reserve(Item item) {
		returned.add(item);
	}

	@Override
	public void commit() {
		for (Item item : returned) {
			ItemStack stack = new ItemStack(item);
			for (Container container : containers) {
				for (int slot = 0; slot < container.getContainerSize() && !stack.isEmpty(); slot++) {
					ItemStack there = container.getItem(slot);
					if (there.isEmpty() && container.canPlaceItem(slot, stack)) {
						container.setItem(slot, stack.copyAndClear());
					} else if (ItemStack.isSameItemSameComponents(there, stack) && there.getCount() < there.getMaxStackSize()) {
						there.grow(1);
						stack.setCount(0);
					}
				}
				container.setChanged();
			}
			if (!stack.isEmpty()) {
				context.dropOrGive(home, stack, null);
			}
		}
		returned.clear();
	}

	@Override
	public boolean infinite() {
		return false;
	}

	@Override
	public boolean receivesItems() {
		return true;
	}
}
