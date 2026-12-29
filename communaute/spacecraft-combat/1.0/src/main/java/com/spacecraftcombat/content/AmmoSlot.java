package com.spacecraftcombat.content;

import com.spacecraft.combat.Magazine;
import com.spacecraft.combat.WeaponSettings;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.item.ConstructionShortcuts;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.conveyor.ConveyorNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Bloc à un emplacement de munitions, rempli par les convoyeurs. */
public abstract class AmmoSlot extends SEBlockEntity implements WorldlyContainer {
	private static final String ROUNDS = "rounds";
	private static final int[] NONE = new int[0];
	private final CombatContent.@Nullable Ammo ammo;
	private final @Nullable Magazine magazine;
	private NonNullList<ItemStack> stock = NonNullList.withSize(1, ItemStack.EMPTY);

	protected AmmoSlot(BlockEntityType<?> type, BlockPos pos, BlockState state, CombatContent.@Nullable Ammo ammo) {
		super(type, pos, state);
		this.ammo = ammo;
		this.magazine = ammo == null ? null : new Magazine(ammo.rounds());
	}

	public CombatContent.@Nullable Ammo ammo() {
		return ammo;
	}

	/** Coups disponibles, −1 sans munition physique. */
	public int rounds() {
		return magazine == null ? -1 : magazine.available(accepts(stock.getFirst()) ? stock.getFirst().getCount() : 0);
	}

	protected boolean takeRound() {
		if (magazine == null) {
			return true;
		}
		boolean taken = magazine.fire(() -> {
			ItemStack stack = stock.getFirst();
			if (!accepts(stack)) {
				return false;
			}
			stack.shrink(1);
			return true;
		});
		if (taken) {
			setChanged();
		}
		return taken;
	}

	private boolean accepts(ItemStack stack) {
		return ammo != null && !stack.isEmpty() && stack.is(ammo.item());
	}

	protected void refill(GridContext context) {
		if (ammo == null || level == null || !isFunctional()
			|| Math.floorMod(level.getGameTime() + worldPosition.asLong() * 31, Math.max(1, WeaponSettings.ammoPullInterval)) != 0) {
			return;
		}
		int want = ammo.buffer() - stock.getFirst().getCount();
		ConveyorNetwork network = want <= 0 ? null : context.grid().conveyorNetwork(gridPos());
		if (network != null && network.pull(this::accepts, want, null, this, 0, 1) > 0) {
			setChanged();
		}
	}

	@Override
	public int getContainerSize() {
		return 1;
	}

	@Override
	public int getMaxStackSize() {
		return ammo == null ? 1 : ammo.buffer();
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return accepts(stack);
	}

	@Override
	public boolean isEmpty() {
		return stock.getFirst().isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		return stock.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		ItemStack removed = ContainerHelper.removeItem(stock, slot, count);
		if (!removed.isEmpty()) {
			setChanged();
		}
		return removed;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return ContainerHelper.takeItem(stock, slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		ItemStack admitted = ConstructionShortcuts.admit(stack);
		stock.set(slot, admitted);
		admitted.limitSize(getMaxStackSize(admitted));
		setChanged();
	}

	@Override
	public void clearContent() {
		stock.clear();
	}

	@Override
	public boolean stillValid(Player player) {
		return super.stillValid(player);
	}

	@Override
	public int[] getSlotsForFace(Direction direction) {
		return NONE;
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction direction) {
		return false;
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction direction) {
		return false;
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		stock = NonNullList.withSize(1, ItemStack.EMPTY);
		ContainerHelper.loadAllItems(input, stock);
		if (magazine != null) {
			magazine.setRounds(input.getIntOr(ROUNDS, 0));
		}
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, stock, false);
		if (magazine != null && magazine.rounds() > 0) {
			output.putInt(ROUNDS, magazine.rounds());
		}
	}
}
