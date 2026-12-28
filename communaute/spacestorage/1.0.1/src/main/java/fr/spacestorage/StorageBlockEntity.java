package fr.spacestorage;

import com.spacecraft.access.AccessRules;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.conveyor.ConveyorEndpoint;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.power.SuppliedPower;
import com.spacecraft.ship.ShipEntity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Ne contient rien lui-même : il ouvre les conteneurs du réseau de convoyeurs, sur place. */
public final class StorageBlockEntity extends SEBlockEntity implements MenuProvider, PowerConsumer {
	/** Les chiffres de l'écran se lisent d'assez près : au-delà, rien n'est compté ni envoyé. */
	private static final double PANEL_DISTANCE = 40.0;

	private final SuppliedPower supplied = new SuppliedPower();
	private StoragePayloads.@Nullable Panel panel;
	/** Les joueurs proches qui ont déjà reçu {@link #panel}. */
	private final Set<UUID> told = new HashSet<>();
	private long nextPanel;

	public StorageBlockEntity(BlockPos pos, BlockState state) {
		super(StorageBlocks.STORAGE_ENTITY, pos, state);
	}

	// ---------------------------------------------------------------- énergie

	@Override
	public PowerPriority priority() {
		return PowerPriority.UTILITY;
	}

	@Override
	public double maxDemand() {
		return StorageConfig.storageKw / 1000.0;
	}

	@Override
	public double demand() {
		return isWorking() ? maxDemand() : 0.0;
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		if (level != null) {
			supplied.set(satisfaction, level.getGameTime());
		}
	}

	/** Allumé, entier et alimenté. */
	public boolean online() {
		return isWorking() && level != null && (StorageConfig.storageKw <= 0.0 || supplied.get(level.getGameTime()) > 0.01);
	}

	@Override
	public void serverTick(GridContext context) {
		boolean lit = online();
		BlockState state = getBlockState();
		if (state.getValue(StorageBlock.LIT) != lit) {
			context.setBlockState(gridPos(), state.setValue(StorageBlock.LIT, lit), Block.UPDATE_CLIENTS);
		}
		long now = context.level().getGameTime();
		if (now >= nextPanel) {
			nextPanel = now + (lit ? updatePanel(context) : 10);
		}
	}

	/** Compte pour l'écran du bloc et prévient les joueurs proches. Rend le délai avant le prochain compte. */
	private int updatePanel(GridContext context) {
		ShipEntity ship = context.ship().orElse(null) instanceof ShipEntity on ? on : null;
		Vec3 center = Vec3.atCenterOf(gridPos());
		Vec3 place = ship == null ? center : ship.getTransform().toWorld(center);
		List<ServerPlayer> near = new ArrayList<>();
		for (Player player : context.level().players()) {
			if (player instanceof ServerPlayer one && one.distanceToSqr(place) < PANEL_DISTANCE * PANEL_DISTANCE && ServerPlayNetworking.canSend(one, StoragePayloads.Panel.TYPE)) {
				near.add(one);
			}
		}
		told.removeIf(id -> near.stream().noneMatch(player -> player.getUUID().equals(id)));
		if (near.isEmpty()) {
			panel = null;
			return 20;
		}
		int containers = 0, used = 0, slots = 0, seen = 0;
		long total = 0;
		var network = context.grid().conveyorNetwork(gridPos());
		for (ConveyorEndpoint endpoint : network == null ? List.<ConveyorEndpoint>of() : network.endpoints()) {
			// Tout le monde lit cet écran : seulement ce qui est au propriétaire du bloc ou à son équipe.
			if (endpoint instanceof SEBlockEntity block && (block.isRemoved() || !block.isFunctional() || !block.isContentSaved()
				|| !AccessRules.ownersAllied(context.level(), AccessRules.ownerOf(this), AccessRules.ownerNameOf(this), AccessRules.ownerOf(block), AccessRules.ownerNameOf(block)))) {
				continue;
			}
			Container container = endpoint.conveyorInventory();
			boolean stores = false;
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				seen++;
				if (StorageMenu.stores(endpoint, slot)) {
					int count = container.getItem(slot).getCount();
					stores = true;
					slots++;
					used += count > 0 ? 1 : 0;
					total += count;
				}
			}
			containers += stores ? 1 : 0;
		}
		var fresh = new StoragePayloads.Panel(ship == null ? -1 : ship.getId(), gridPos(), containers, used, slots, total);
		if (!fresh.equals(panel)) {
			panel = fresh;
			told.clear();
		}
		for (ServerPlayer player : near) {
			if (told.add(player.getUUID())) {
				ServerPlayNetworking.send(player, fresh);
			}
		}
		return Math.clamp(seen / 400, 10, 60);
	}

	// ---------------------------------------------------------------- réseau

	/** Les conteneurs reliés que ce joueur a le droit d'ouvrir. */
	List<ConveyorEndpoint> endpoints(Player player) {
		GridContext context = gridContext();
		var network = context == null || !online() ? null : context.grid().conveyorNetwork(gridPos());
		if (network == null) {
			return List.of();
		}
		List<ConveyorEndpoint> endpoints = new ArrayList<>();
		for (ConveyorEndpoint endpoint : network.endpoints()) {
			if (usable(endpoint, player)) {
				endpoints.add(endpoint);
			}
		}
		return endpoints;
	}

	private static boolean usable(ConveyorEndpoint endpoint, Player player) {
		if (endpoint instanceof SEBlockEntity block) {
			return !block.isRemoved() && block.isFunctional() && block.isContentSaved()
				&& AccessRules.mayAccess(player, AccessRules.ownerOf(block), AccessRules.ownerNameOf(block));
		}
		return !(endpoint instanceof BlockEntity block) || !block.isRemoved();
	}

	// ---------------------------------------------------------------- écran

	@Override
	public Component getDisplayName() {
		return customName() == null ? getBlockState().getBlock().getName() : terminalName();
	}

	@Override
	public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
		return new StorageMenu(containerId, inventory, this);
	}
}
