package fr.spacedeco.trap;

import com.spacecraft.access.AccessRules;
import com.spacecraft.content.block.door.DoorObstruction;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.config.ConfigField;
import com.spacecraft.logic.config.ConfigSchema;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.logic.config.Configurable;
import com.spacecraft.logic.config.CopyableSettings;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** Le mécanisme d'une trappe. Au repos, il ne fait rien : deux comparaisons par tick. */
public final class TrapBlockEntity extends SEBlockEntity implements Configurable {
	public static final int FIELD_REDSTONE = ConfigSchema.FIRST_BLOCK_FIELD, FIELD_AUTO = FIELD_REDSTONE + 1;
	private static final ConfigSchema SCHEMA = ConfigSchema.of(ConfigField.bool(FIELD_REDSTONE, "gui.spacecraft.config.door.redstone"),
		ConfigField.bool(FIELD_AUTO, "gui.spacedeco.config.trap.auto"));
	private static final CopyableSettings COPYABLE = new CopyableSettings(List.of(FIELD_REDSTONE, FIELD_AUTO), List.of());
	/** Ticks entre deux regards autour d'une trappe automatique, et entre deux essais pour se refermer. */
	private static final int WATCH_TICKS = 4, RETRY_TICKS = 10;
	/** Ce qui ne doit pas être écrasé : tout ce qui dépasse dans la case. */
	private static final VoxelShape PASSAGE = Shapes.box(0.02, 0.02, 0.02, 0.98, 0.98, 0.98);

	private boolean open;
	/** 0 : fermée, {@link TrapBlock#steps} : ouverte. */
	private int step;
	private boolean settled;
	private boolean redstone, auto;
	private boolean powered, near;
	private boolean signalDirty = true;
	/** Quelqu'un gênait : elle se refermera dès que la place est libre. */
	private boolean closeLater;
	private @Nullable UUID lastUser;

	public TrapBlockEntity(BlockPos pos, BlockState state) {
		super(TrapBlocks.ENTITY, pos, state);
	}

	public boolean isOpen() {
		return open;
	}

	void signalChanged() {
		signalDirty = true;
	}

	// ---------------------------------------------------------------- à chaque tick

	@Override
	public void serverTick(GridContext context) {
		if (!(getBlockState().getBlock() instanceof TrapBlock block)) {
			return;
		}
		if (!settled) {
			settle(block);
		}
		if (redstone && signalDirty && !context.isShip()) {
			readSignal(context);
		}
		long now = context.level().getGameTime() + gridPos().hashCode();
		if (auto && now % WATCH_TICKS == 0) {
			watch(context, block);
		}
		int goal = open ? block.steps() : 0;
		if (step != goal) {
			if (isWorking()) {
				move(context, block);
			}
		} else if (closeLater && now % RETRY_TICKS == 0) {
			command(context, false, null);
		}
	}

	/** Au chargement, ou après une copie : les panneaux du bloc disent où elle en est. */
	private void settle(TrapBlock block) {
		settled = true;
		switch (getBlockState().getValue(TrapBlock.PANEL)) {
			case CLOSED -> {
				open = false;
				step = 0;
			}
			case MOVING -> step = 1;
			case OPEN -> {
				open = true;
				step = block.steps();
			}
		}
		near = open;
	}

	private void move(GridContext context, TrapBlock block) {
		int half = block.steps() / 2, next = step + (open ? 1 : -1);
		if (!open && step >= half && next < half && obstructed(context)) {
			reopen(context);
			return;
		}
		step = next;
		TrapPanel panel = step == 0 ? TrapPanel.CLOSED : step < half ? TrapPanel.MOVING : TrapPanel.OPEN;
		if (getBlockState().getValue(TrapBlock.PANEL) != panel) {
			show(context, block, panel);
		}
		if (step == 0) {
			closeLater = false;
		}
	}

	private void show(GridContext context, TrapBlock block, TrapPanel panel) {
		for (BlockPos cell : FootprintBlock.cells(getBlockState(), gridPos())) {
			BlockState there = context.getBlockState(cell);
			if (there.getBlock() == block && there.getValue(TrapBlock.PANEL) != panel) {
				context.setBlockState(cell, there.setValue(TrapBlock.PANEL, panel), Block.UPDATE_ALL);
			}
		}
	}

	private boolean obstructed(GridContext context) {
		for (BlockPos cell : FootprintBlock.cells(getBlockState(), gridPos())) {
			if (DoorObstruction.obstructed(context, cell, PASSAGE)) {
				return true;
			}
		}
		return false;
	}

	// ---------------------------------------------------------------- ordres

	/** Ouvre ou ferme. Faux si rien ne change ou si quelqu'un gêne. */
	public boolean command(GridContext context, boolean wanted, @Nullable Player by) {
		if (!(getBlockState().getBlock() instanceof TrapBlock block) || !isWorking()) {
			return false;
		}
		if (!settled) {
			settle(block);
		}
		if (by != null) {
			lastUser = by.getUUID();
			closeLater = false;
		}
		if (open == wanted) {
			return false;
		}
		if (!wanted && step >= block.steps() / 2 && obstructed(context)) {
			closeLater |= by == null;
			tellObstructed(context, by != null);
			return false;
		}
		open = wanted;
		setChanged();
		announce(context, block);
		return true;
	}

	private void reopen(GridContext context) {
		open = true;
		closeLater = redstone || auto;
		setChanged();
		if (getBlockState().getBlock() instanceof TrapBlock block) {
			announce(context, block);
		}
		tellObstructed(context, true);
	}

	private void tellObstructed(GridContext context, boolean asked) {
		if (asked && lastUser != null && context.level().getPlayerByUUID(lastUser) instanceof ServerPlayer player) {
			player.sendOverlayMessage(Component.translatable("message.spacecraft.door.obstructed"));
		}
	}

	/** Le son, et le départ du mouvement chez tous ceux qui voient la trappe. */
	private void announce(GridContext context, TrapBlock block) {
		context.playSound(gridPos(), block.style.sound(open), 0.5F + block.size * 0.1F, block.style.pitch(block.size));
		Entity ship = context.ship().orElse(null);
		TrapMotion motion = new TrapMotion(ship == null ? -1 : ship.getId(), gridPos(), open, step);
		for (ServerPlayer player : ship != null ? PlayerLookup.tracking(ship) : PlayerLookup.tracking((ServerLevel) context.level(), gridPos())) {
			if (ServerPlayNetworking.canSend(player, TrapMotion.TYPE)) {
				ServerPlayNetworking.send(player, motion);
			}
		}
	}

	private void readSignal(GridContext context) {
		signalDirty = false;
		boolean signal = false;
		for (BlockPos cell : FootprintBlock.cells(getBlockState(), gridPos())) {
			signal |= context.level().hasNeighborSignal(cell);
		}
		if (signal != powered) {
			powered = signal;
			setChanged();
			closeLater = false;
			command(context, signal, null);
		}
	}

	/** Automatique : elle s'ouvre pour ceux qui y ont droit, et se referme derrière eux. */
	private void watch(GridContext context, TrapBlock block) {
		Vec3 center = context.toWorld(FootprintBlock.center(getBlockState(), gridPos()));
		double reach = block.size / 2.0 + 2.0;
		boolean someone = false;
		for (Player player : context.level().players()) {
			if (player.getBoundingBox().distanceToSqr(center) < reach * reach && player.isAlive() && !player.isSpectator()
				&& AccessRules.mayAccess(player, context, this)) {
				someone = true;
				break;
			}
		}
		if (someone != near) {
			near = someone;
			closeLater = false;
			command(context, someone, null);
		}
	}

	// ---------------------------------------------------------------- réglages

	public boolean reactsToRedstone() {
		return redstone;
	}

	public boolean isAutomatic() {
		return auto;
	}

	public boolean setRedstone(boolean value) {
		if (redstone == value) {
			return false;
		}
		redstone = value;
		powered = false;
		signalDirty = true;
		closeLater = false;
		setChanged();
		return true;
	}

	public boolean setAutomatic(boolean value) {
		if (auto == value) {
			return false;
		}
		auto = value;
		near = open;
		closeLater = false;
		setChanged();
		return true;
	}

	@Override
	public ConfigSchema schema() {
		return SCHEMA;
	}

	@Override
	public boolean configure(ServerPlayer player, int field, ConfigValue value) {
		return value instanceof ConfigValue.Bool bool
			&& (field == FIELD_REDSTONE ? setRedstone(bool.value()) : field == FIELD_AUTO && setAutomatic(bool.value()));
	}

	@Override
	public @Nullable ConfigValue configValue(int field) {
		return field == FIELD_REDSTONE ? new ConfigValue.Bool(redstone) : field == FIELD_AUTO ? new ConfigValue.Bool(auto) : null;
	}

	@Override
	public CopyableSettings copyable() {
		return COPYABLE;
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		open = input.getBooleanOr("open", false);
		redstone = input.getBooleanOr("redstone", false);
		auto = input.getBooleanOr("auto", false);
		powered = input.getBooleanOr("powered", false);
		settled = false;
		signalDirty = true;
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putBoolean("open", open);
		output.putBoolean("redstone", redstone);
		output.putBoolean("auto", auto);
		output.putBoolean("powered", powered);
	}
}
