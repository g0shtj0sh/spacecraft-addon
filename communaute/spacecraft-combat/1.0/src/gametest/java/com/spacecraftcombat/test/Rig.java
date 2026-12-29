package com.spacecraftcombat.test;

import com.mojang.authlib.GameProfile;
import com.spacecraft.combat.WeaponBlockEntity;
import com.spacecraft.combat.WeaponSettings;
import com.spacecraft.combat.Shooter;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.block.multicell.AutoOrientation;
import com.spacecraft.content.block.multicell.FootprintEntityBlock;
import com.spacecraft.content.blockentity.BatteryBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.logic.RateLimits;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipSettings;
import com.spacecraft.ship.storage.ShipBlockStorage;
import com.spacecraftcombat.combat.ShotSystem;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.control.Domain;
import com.spacecraftcombat.control.FireControl;
import com.spacecraftcombat.net.CombatNet;
import com.spacecraftcombat.net.CommandPayload;
import com.spacecraftcombat.weapon.CombatArm;
import com.spacecraftcombat.weapon.CombatWeaponBlockEntity;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Vaisseau d'essai : une dalle, des modules rangés dessus, les armes pointées vers le haut. */
final class Rig {
	static final int SIZE = 7;

	/** Joueur factice en survie. */
	private static final class Pilot extends ServerPlayer {
		Pilot(MinecraftServer server, ServerLevel level, GameProfile profile, ClientInformation information) {
			super(server, level, profile, information);
		}

		@Override
		public GameType gameMode() {
			return GameType.SURVIVAL;
		}
	}

	static final class Plan {
		final ShipBlockStorage storage = new ShipBlockStorage();
		private final Set<BlockPos> used = new HashSet<>();
		private final Map<String, BlockPos> parts = new LinkedHashMap<>();

		Plan() {
			for (int x = 0; x < SIZE; x++) {
				for (int z = 0; z < SIZE; z++) {
					storage.setBlockState(new BlockPos(x, 0, z), ModBlocks.LIGHT_ARMOR_BLOCK.defaultBlockState());
				}
			}
		}

		/** Pose un module sur la dalle, à la première place libre. */
		Plan add(String name, Block block, Direction front) {
			Direction up = front.getAxis().isVertical() ? Direction.NORTH : Direction.UP;
			BlockState state = block instanceof FootprintEntityBlock footprint ? footprint.mainState(AutoOrientation.of(front, up))
				: block.defaultBlockState().hasProperty(SEBlock.FACING) ? block.defaultBlockState().setValue(SEBlock.FACING, front) : block.defaultBlockState();
			Map<BlockPos, BlockState> cells = new LinkedHashMap<>();
			cells.put(BlockPos.ZERO, state);
			if (block instanceof MultiCellBlock large) {
				for (MultiCellBlock.Cell cell : large.secondaryCells(state, BlockPos.ZERO)) {
					cells.put(cell.pos(), cell.state());
				}
			}
			int low = cells.keySet().stream().mapToInt(BlockPos::getY).min().orElse(0);
			for (int x = 0; x < SIZE; x++) {
				for (int z = 0; z < SIZE; z++) {
					BlockPos main = new BlockPos(x, 1 - low, z);
					if (cells.keySet().stream().map(main::offset).allMatch(pos -> pos.getX() >= 0 && pos.getX() < SIZE && pos.getZ() >= 0 && pos.getZ() < SIZE
						&& !used.contains(pos.atY(0)))) {
						cells.forEach((offset, part) -> {
							storage.setBlockState(main.offset(offset), part);
							used.add(main.offset(offset).atY(0));
						});
						parts.put(name, main);
						return this;
					}
				}
			}
			throw new IllegalStateException("plus de place pour " + name);
		}

		Plan weapon(String name, String id) {
			return add(name, weaponBlock(id), Direction.UP);
		}

		Plan device(String id) {
			return add(id, CombatContent.block(id), Direction.NORTH);
		}

		Plan batteries(int count) {
			for (int i = 0; i < count; i++) {
				add("battery" + i, ModBlocks.ADVANCED_BATTERY, Direction.NORTH);
			}
			return this;
		}

		/** Verrière : un mur de vitres blindées devant le poste. */
		Plan window(BlockPos from, BlockPos to) {
			for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
				storage.setBlockState(pos.immutable(), ModBlocks.WINDOW_BLOCK.defaultBlockState());
			}
			return this;
		}

		/** Garde ces rangées libres pour les modules posés à la main. */
		Plan reserve(int rows) {
			for (int x = 0; x < SIZE; x++) {
				for (int z = 0; z < rows; z++) {
					used.add(new BlockPos(x, 0, z));
				}
			}
			return this;
		}

		Plan at(String name, Block block, Direction front, BlockPos main) {
			BlockState state = ((FootprintEntityBlock) block).mainState(AutoOrientation.of(front, Direction.UP));
			storage.setBlockState(main, state);
			for (MultiCellBlock.Cell cell : ((MultiCellBlock) block).secondaryCells(state, main)) {
				storage.setBlockState(cell.pos(), cell.state());
			}
			parts.put(name, main);
			return this;
		}

		Rig spawn(ServerLevel level, BlockPos origin) {
			return new Rig(null, level, storage, parts, origin);
		}

		Rig spawn(GameTestHelper helper, BlockPos origin) {
			return new Rig(helper, storage, parts, origin);
		}
	}

	final GameTestHelper helper;
	final ServerLevel level;
	final ShipEntity ship;
	final Map<String, BlockPos> parts;
	private final List<ServerPlayer> crew = new ArrayList<>();

	Rig(GameTestHelper helper, ShipBlockStorage storage, Map<String, BlockPos> parts, BlockPos origin) {
		this(helper, helper.getLevel(), storage, parts, helper.absolutePos(origin));
	}

	Rig(@Nullable GameTestHelper helper, ServerLevel level, ShipBlockStorage storage, Map<String, BlockPos> parts, BlockPos origin) {
		this.helper = helper;
		this.level = level;
		this.parts = parts;
		// L'origine d'un essai est tirée au sort : sans cela, une cible peut naître dans un chunk qui ne bat pas.
		ChunkPos home = ChunkPos.containing(origin);
		for (int x = -1; x <= 1; x++) {
			for (int z = -1; z <= 1; z++) {
				level.setChunkForced(home.x() + x, home.z() + z, true);
			}
		}
		this.ship = ShipEntity.create(level, storage, origin);
		if (!level.addFreshEntity(ship)) {
			throw new IllegalStateException("vaisseau refusé");
		}
		// Sans propriétaire, un tireur n'a le droit d'abîmer rien en multijoueur (règle native).
		ship.setOwner(UUID.randomUUID(), "essai");
		for (String name : parts.keySet()) {
			if (part(name) instanceof BatteryBlockEntity battery) {
				battery.setStored(battery.capacity());
			}
			part(name).setPlacer(UUID.randomUUID());
		}
	}

	static void settings() {
		WeaponSettings.mode = WeaponSettings.Mode.ON;
		ShipSettings.gravityEnabled = false;
	}

	static Block weaponBlock(String id) {
		return switch (id) {
			case "gatling" -> ModBlocks.GATLING_GUN;
			case "standard_missile" -> ModBlocks.MISSILE_LAUNCHER;
			default -> CombatContent.block(id);
		};
	}

	/** Plaque carrée de blindage, 3 × 3 autour de cette position monde, d'épaisseur donnée par la liste (bas en haut). */
	static Rig plate(GameTestHelper helper, Vec3 center, Block... layers) {
		ShipBlockStorage storage = new ShipBlockStorage();
		for (int y = 0; y < layers.length; y++) {
			for (int x = 0; x < 5; x++) {
				for (int z = 0; z < 5; z++) {
					storage.setBlockState(new BlockPos(x, y, z), layers[y].defaultBlockState());
				}
			}
		}
		BlockPos cell = BlockPos.containing(center).subtract(helper.absolutePos(BlockPos.ZERO));
		return new Rig(helper, storage, Map.of(), cell.offset(-2, 0, -2));
	}

	SEBlockEntity part(String name) {
		return (SEBlockEntity) ship.blockEntityHost().get(parts.get(name));
	}

	<T> T part(String name, Class<T> type) {
		return type.cast(part(name));
	}

	CombatArm arm(String name) {
		return (CombatArm) part(name);
	}

	Domain domain() {
		return FireControl.domain(level, ship);
	}

	ShotSystem shots() {
		return FireControl.of(level).shots();
	}

	/** Remplit la munition et la charge, comme une arme prête. */
	CombatArm ready(String name) {
		CombatArm arm = arm(name);
		load(name, 64);
		arm.combat$core().cycle().restore(arm.combat$core().def().spec().energyPerShotKj(), 0, Long.MIN_VALUE);
		return arm;
	}

	void load(String name, int count) {
		CombatContent.Ammo ammo = CombatContent.ammo(arm(name).combat$core().weaponId());
		if (ammo != null) {
			((Container) part(name)).setItem(0, new ItemStack(ammo.item(), count));
		}
	}

	void continuous(String name, boolean on) {
		if (part(name) instanceof WeaponBlockEntity gun) {
			gun.setContinuous(on);
		} else {
			part(name, CombatWeaponBlockEntity.class).setContinuous(on);
		}
	}

	/** Un départ immédiat, hors cadence, avec le calcul normal du trajet et de l'impact. */
	long launch(String name) {
		CombatArm arm = arm(name);
		SEBlockEntity block = arm.combat$block();
		return shots().launch(block.gridContext(), arm.combat$core().def(), block.gridPos(), arm.combat$breech(), arm.combat$muzzle(), arm.combat$axis(),
			Shooter.of(block.gridContext(), block, null), domain().id());
	}

	Vec3 muzzle(String name) {
		return ship.gridContext().toWorld(arm(name).combat$muzzle());
	}

	/** PV perdus par cette case ; un bloc détruit a perdu tous les siens. */
	double lost(BlockPos pos, Block block) {
		double max = ConstructionDefinitions.get(block.defaultBlockState()).maxIntegrity();
		if (ship.isRemoved() || ship.getBlockState(pos).isAir()) {
			return max;
		}
		ConstructionState state = ConstructionService.read(ship.gridContext(), pos);
		return state == null ? 0 : max - state.integrity();
	}

	double lost(int layer, Block block) {
		double sum = 0;
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				sum += lost(new BlockPos(x, layer, z), block);
			}
		}
		return sum;
	}

	double worst(int layer, Block block) {
		double max = 0;
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				max = Math.max(max, lost(new BlockPos(x, layer, z), block));
			}
		}
		return max;
	}

	void hurt(String name, double points) {
		ConstructionService.damage(ship.gridContext(), parts.get(name), (float) points, level.getRandom());
	}

	double maxIntegrity(String name) {
		return ConstructionDefinitions.get(ship.getBlockState(parts.get(name))).maxIntegrity();
	}

	ServerPlayer player(String name) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
		Pilot player = new Pilot(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		player.setGameMode(GameType.SURVIVAL);
		Vec3 at = ship.gridContext().toWorld(Vec3.atCenterOf(new BlockPos(3, 3, 3)));
		player.snapTo(at.x, at.y, at.z, 0, 0);
		RateLimits.forget(player);
		crew.add(player);
		return player;
	}

	ServerPlayer pilot(String seat) {
		ServerPlayer player = player("pilot" + crew.size());
		ship.setOwner(player.getUUID(), player.getScoreboardName());
		helper.assertValueEqual(ship.trySeat(player, parts.get(seat)), InteractionResult.SUCCESS, "pilote assis");
		return player;
	}

	static boolean send(ServerPlayer player, CommandPayload.Op op, int a, int b) {
		return CombatNet.receive(player, CommandPayload.of(op, a, b));
	}

	static boolean send(ServerPlayer player, CommandPayload.Op op, int a, long id) {
		return CombatNet.receive(player, new CommandPayload(op, a, 0, id, Vec3.ZERO, Vec3.ZERO, ""));
	}

	void remove() {
		for (ServerPlayer player : crew) {
			player.stopRiding();
			level.getServer().getPlayerList().remove(player);
		}
		ship.discard();
	}
}
