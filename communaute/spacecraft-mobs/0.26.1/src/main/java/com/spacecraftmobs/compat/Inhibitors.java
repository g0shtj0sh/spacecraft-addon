package com.spacecraftmobs.compat;

import com.google.common.collect.MapMaker;
import com.spacecraft.content.block.ConstructibleBehaviour;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.GridContext;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.storage.ShipBlockStorage;
import com.spacecraftmobs.Inhibitor;
import com.spacecraftmobs.InhibitorBlockEntity;
import com.spacecraftmobs.InhibitorMenu;
import com.spacecraftmobs.InhibitorTank;
import com.spacecraftmobs.SpaceCraftMobs;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ce que protègent les inhibiteurs allumés : à bord, tout le vaisseau et lui seul ; au sol, un carré de 2 chunks sur 2, sur toute la hauteur du monde,
 * vaisseaux compris. Aucun mangeur, même le maxi, n'y abîme un bloc.
 */
public final class Inhibitors {
	/** Carré de 2 x 2 chunks : celui de l'inhibiteur et ses voisins les plus proches. */
	public record Zone(int minX, int minZ) {
		public static Zone around(BlockPos pos) {
			return new Zone((pos.getX() >> 4) - ((pos.getX() & 15) < 8 ? 1 : 0) << 4, (pos.getZ() >> 4) - ((pos.getZ() & 15) < 8 ? 1 : 0) << 4);
		}

		private boolean contains(Vec3 at) {
			return at.x >= minX && at.x < minX + 32 && at.z >= minZ && at.z < minZ + 32;
		}

		private boolean touches(AABB area) {
			return area.maxX >= minX && area.minX <= minX + 32 && area.maxZ >= minZ && area.minZ <= minZ + 32;
		}
	}

	/**
	 * Inhibiteurs allumés au sol, gardés avec le monde : la zone tient même quand le chunk de l'inhibiteur n'est pas chargé et que celui d'à côté l'est,
	 * sinon un maxi pourrait y entrer par le bord.
	 */
	private static final class Lit extends SavedData {
		private static final SavedDataType<Lit> TYPE = new SavedDataType<>(SpaceCraftMobs.id("inhibitors"), () -> new Lit(List.of()),
				BlockPos.CODEC.listOf().xmap(Lit::new, lit -> List.copyOf(lit.blocks)), null);
		private final Set<BlockPos> blocks;

		private Lit(List<BlockPos> blocks) {
			this.blocks = new HashSet<>(blocks);
		}

		private static Lit of(ServerLevel level) {
			return level.getDataStorage().computeIfAbsent(TYPE);
		}
	}

	private record Known(ShipBlockStorage storage, long version, List<BlockPos> blocks) {}

	/** Clés comparées par identité : en solo, le vaisseau du client et celui du serveur ont le même numéro. */
	private static final Map<ShipEntity, Known> ABOARD = new MapMaker().weakKeys().makeMap();

	private Inhibitors() {}

	public static void initialize() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			for (ShipEntity ship : List.copyOf(ShipManager.get(level).ships()))
				if (Hulls.alive(ship))
					for (BlockPos pos : aboard(ship))
						if (lit(ship.getBlockState(pos)))
							new Aboard(ship, pos).burnTick();
		});
	}

	/** Un inhibiteur au sol s'allume (ou l'est toujours), ou s'éteint. */
	public static void mark(ServerLevel level, BlockPos pos, boolean on) {
		Lit lit = Lit.of(level);

		if (on ? lit.blocks.add(pos.immutable()) : lit.blocks.remove(pos))
			lit.setDirty();
	}

	/** Inhibiteurs de ce vaisseau, allumés ou non ; relus seulement quand un de ses blocs a changé. */
	public static List<BlockPos> aboard(ShipEntity ship) {
		ShipBlockStorage storage = ship.getStorage();
		Known known = ABOARD.get(ship);

		if (known != null && known.storage() == storage && known.version() == storage.modificationCount())
			return known.blocks();

		long version = storage.modificationCount();
		List<BlockPos> found = new ArrayList<>();
		storage.forEachBlock((x, y, z, state) -> {
			if (state.getBlock() instanceof Inhibitor)
				found.add(new BlockPos(x, y, z));
		});
		ABOARD.put(ship, new Known(storage, version, found));
		return found;
	}

	private static boolean lit(BlockState state) {
		return state.getBlock() instanceof Inhibitor && state.getValue(Inhibitor.LIT);
	}

	/** Ce vaisseau porte-t-il un inhibiteur allumé ? Il est alors protégé en entier. */
	public static boolean guards(ShipEntity ship) {
		for (BlockPos pos : aboard(ship))
			if (lit(ship.getBlockState(pos)))
				return true;

		return false;
	}

	/** Zones au sol qui touchent cette boîte. */
	public static List<Zone> zones(ServerLevel level, AABB area) {
		Lit lit = Lit.of(level);

		if (lit.blocks.isEmpty())
			return List.of();

		// Cassé ou emporté par un vaisseau. Chunk pas chargé : on croit ce qu'on en savait.
		if (lit.blocks.removeIf(pos -> level.isLoaded(pos) && !lit(level.getBlockState(pos))))
			lit.setDirty();

		List<Zone> zones = new ArrayList<>();

		for (BlockPos pos : lit.blocks) {
			Zone zone = Zone.around(pos);

			if (zone.touches(area))
				zones.add(zone);
		}

		return zones;
	}

	public static boolean covers(List<Zone> zones, Vec3 at) {
		for (Zone zone : zones)
			if (zone.contains(at))
				return true;

		return false;
	}

	/** Ce bloc de coque est-il protégé ? */
	public static boolean protects(ServerLevel level, Hulls.Hull hull, BlockPos block) {
		if (hull.ship() != null && guards(hull.ship()))
			return true;

		Vec3 at = hull.toWorld(Vec3.atCenterOf(block));
		return covers(zones(level, new AABB(at, at)), at);
	}

	/** Ouvre l'écran d'un inhibiteur à bord. */
	public static void open(ServerPlayer player, ShipEntity ship, BlockPos pos) {
		GridContext grid = ship.gridContext();

		if (!BuildStage.isOperational(ship.getBlockState(pos))) {
			ConstructibleBehaviour.notFunctionalMessage(grid, ship.getBlockState(pos), pos, player);
			return;
		}

		InhibitorMenu.open(player, new Aboard(ship, pos.immutable()), user -> !ship.isRemoved() && ship.getBlockState(pos).getBlock() instanceof Inhibitor && BuildStage.isOperational(ship.getBlockState(pos)) && grid.canInteract(user, pos), true);
	}

	/** Cristaux en réserve dans ce bloc du vaisseau. */
	public static int fuel(ShipEntity ship, BlockPos pos) {
		return new Aboard(ship, pos).fuel();
	}

	/** À bord, il n'y a pas d'entité de bloc : la réserve est dans les données que SpaceCraft garde pour elle, et qu'il lui rend au désassemblage. */
	public record Aboard(ShipEntity ship, BlockPos pos) implements InhibitorTank {
		private int read(String key, int max) {
			CompoundTag data = ship.getStorage().getBlockEntityData(pos);
			return data == null ? 0 : Mth.clamp(data.getIntOr(key, 0), 0, max);
		}

		@Override
		public int fuel() {
			return read(InhibitorBlockEntity.FUEL, MAX);
		}

		@Override
		public int burn() {
			return read(InhibitorBlockEntity.BURN, MINUTE);
		}

		@Override
		public void store(int fuel, int burn) {
			CompoundTag data = ship.getStorage().getBlockEntityData(pos);

			if (data == null) {
				data = new CompoundTag();
				data.putString("id", SpaceCraftMobs.id("inhibitor").toString());
				ship.getStorage().setBlockEntityData(pos, data);
				data = ship.getStorage().getBlockEntityData(pos);
			}

			data.putInt(InhibitorBlockEntity.FUEL, fuel);
			data.putInt(InhibitorBlockEntity.BURN, burn);
		}

		@Override
		public boolean lit() {
			return Inhibitors.lit(ship.getBlockState(pos));
		}

		@Override
		public void light(boolean on) {
			ship.setBlockState(pos, ship.getBlockState(pos).setValue(Inhibitor.LIT, on));
		}

		@Override
		public boolean working() {
			return BuildStage.isOperational(ship.getBlockState(pos));
		}

		@Override
		public Level level() {
			return ship.level();
		}

		@Override
		public Vec3 at() {
			return ship.getTransform().toWorld(Vec3.atCenterOf(pos));
		}
	}
}
