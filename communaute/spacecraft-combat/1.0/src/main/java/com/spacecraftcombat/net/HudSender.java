package com.spacecraftcombat.net;

import com.spacecraftcombat.bridge.CombatBridge;
import com.spacecraft.combat.WeaponGeometry;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.ship.GyroscopeBlockEntity;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerProducer;
import com.spacecraft.grid.power.PowerReport;
import com.spacecraft.grid.power.PowerStorage;
import com.spacecraft.seat.SeatSession;
import com.spacecraft.shield.ShieldGeneratorBlockEntity;
import com.spacecraftcombat.bridge.ShieldBridge;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.dock.ShipCluster;
import com.spacecraftcombat.control.CommandPost;
import com.spacecraftcombat.control.Designation;
import com.spacecraftcombat.control.DeviceBlockEntity;
import com.spacecraftcombat.control.Domain;
import com.spacecraftcombat.control.FireControl;
import com.spacecraftcombat.control.ShipPrefs;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.data.WeaponDef;
import com.spacecraftcombat.defense.AntiEmpBlockEntity;
import com.spacecraftcombat.module.ModuleState;
import com.spacecraftcombat.power.PowerView;
import com.spacecraftcombat.sim.EmpState;
import com.spacecraftcombat.sim.WeaponCycle;
import com.spacecraftcombat.weapon.CombatArm;
import com.spacecraftcombat.weapon.WeaponCore;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import com.spacecraft.ship.control.SeatFrame;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/** Prépare l'état envoyé aux postes. Un passager sans droits, ou un tiers, ne reçoit jamais rien. */
public final class HudSender {
	private static final int IDLE_TICKS = 5;
	private static final int AXIS_TRACES = 32;
	/** Joueurs qui ont un affichage ouvert : ils reçoivent un état vide en quittant leur poste. */
	private static final Set<UUID> OPEN = new HashSet<>();
	private record Obstacle(float distance, boolean ship) {
		static final Obstacle NONE = new Obstacle(-1, false);
	}

	private static final Map<Long, Obstacle> OBSTACLES = new HashMap<>();

	private HudSender() {
	}

	/** Palier de 10 points le plus proche, de 0 à 10. */
	public static int shieldSteps(double fraction) {
		int step = CombatConfig.catalog().targeting().shieldStepPercent();
		return (int) Math.round(fraction * 100 / step) * step / 10;
	}

	/** Blocs du domaine, parties articulées comprises. */
	public static List<SEBlockEntity> blocks(Domain domain) {
		List<SEBlockEntity> blocks = new ArrayList<>();
		ShipCluster cluster = domain.root().dock().cluster();
		for (ShipEntity ship : cluster == null ? List.of(domain.root()) : cluster.members()) {
			if (ShieldBridge.root(ship) == domain.root() && ship.blockEntityHost() != null) {
				blocks.addAll(ship.blockEntityHost().blockEntities());
			}
		}
		return blocks;
	}

	public static void send(ServerLevel level, FireControl control) {
		long now = level.getGameTime();
		for (ServerPlayer player : level.players()) {
			if (!ServerPlayNetworking.canSend(player, HudPayload.TYPE)) {
				continue;
			}
			SeatSession seat = SeatSession.of(player);
			Domain domain = seat == null || !(seat.ship() instanceof ShipEntity ship) || ship.level() != level ? null : FireControl.domain(level, ship);
			SeatSession session = domain == null ? null : domain.command(player);
			if (session == null) {
				if (OPEN.remove(player.getUUID())) {
					ServerPlayNetworking.send(player, HudPayload.EMPTY);
				}
				continue;
			}
			int interval = domain.computer() == null || domain.designation(player) == null ? IDLE_TICKS : interval(domain);
			boolean opened = OPEN.add(player.getUUID());
			if (opened || (now + player.getId()) % interval == 0) {
				ServerPlayNetworking.send(player, state(level, control, domain, session, player));
			}
		}
	}

	/** Intervalle de calcul de l'ordinateur, allongé par ses avaries. */
	public static int interval(Domain domain) {
		DeviceBlockEntity computer = domain.computerBlock();
		double efficiency = computer == null ? 1 : computer.efficiency();
		return (int) Math.ceil(CombatConfig.catalog().targeting().intervalTicks() / Math.max(0.05, efficiency) - 1e-9);
	}

	public static HudPayload state(ServerLevel level, FireControl control, Domain domain, SeatSession session, ServerPlayer player) {
		long now = level.getGameTime();
		ShipPrefs prefs = domain.prefs();
		List<String> names = new ArrayList<>();
		int[] modes = new int[WeaponCore.GROUPS];
		int[] weights = new int[WeaponCore.GROUPS];
		for (int i = 0; i < WeaponCore.GROUPS; i++) {
			names.add(prefs.name(i));
			modes[i] = prefs.mode(i);
			weights[i] = prefs.weight(i);
		}
		HudPayload.Groups groups = new HudPayload.Groups(names, modes, prefs.order(), weights, prefs.active(), prefs.tracked(), prefs.flags());

		List<CombatArm> sorted = new ArrayList<>(domain.arms());
		sorted.sort(Comparator.comparingLong(arm -> arm.combat$block().blockId()));
		Map<Integer, CombatArm> references = references(prefs, sorted);
		List<HudPayload.Arm> arms = new ArrayList<>();
		int traces = 0;
		for (CombatArm arm : sorted) {
			GridContext context = arm.combat$block().gridContext();
			if (arms.size() >= HudPayload.MAX_ARMS || context == null || !(context.ship().orElse(null) instanceof ShipEntity ship)) {
				continue;
			}
			boolean traced = prefs.has(ShipPrefs.AXES) && (arm.combat$core().groups() & (prefs.active() | 1 << prefs.tracked())) != 0
				&& traces++ < AXIS_TRACES;
			arms.add(arm(control, arm, context, ship, now, traced, references.containsValue(arm)));
		}

		Catalog.Computer computer = domain.computer();
		Designation designation = computer == null ? null : domain.designation(player);
		HudPayload.Target target = designation == null ? null : target(level, designation, session, computer);
		List<HudPayload.Marker> markers = target == null || computer.leadLevel() == 0 ? List.of()
			: markers(level, domain, session, designation, computer, references, now);
		return new HudPayload(true, groups, arms, power(domain, session), shield(domain, now), defense(domain, now),
			computer == null ? -1 : CombatConfig.catalog().targeting().computers().indexOf(computer), target, markers);
	}

	/** Arme de référence de chaque groupe : le choix du pilote, sinon la première dans l'ordre stable. */
	private static Map<Integer, CombatArm> references(ShipPrefs prefs, List<CombatArm> arms) {
		Map<Integer, CombatArm> references = new LinkedHashMap<>();
		for (int group : prefs.order()) {
			for (CombatArm arm : arms) {
				if ((arm.combat$core().groups() & 1 << group) != 0
					&& (!references.containsKey(group) || arm.combat$block().blockId() == prefs.reference(group))) {
					references.put(group, arm);
				}
			}
		}
		return references;
	}

	/** Longueur de la ligne dont le terrain est chargé, par pas d'un demi-chunk. */
	private static double loaded(ServerLevel level, Vec3 from, Vec3 axis, double range) {
		for (double d = 0; d < range; d += 8) {
			if (!level.isLoaded(net.minecraft.core.BlockPos.containing(from.add(axis.scale(d))))) {
				return Math.max(0, d - 8);
			}
		}
		return level.isLoaded(net.minecraft.core.BlockPos.containing(from.add(axis.scale(range)))) ? range : Math.max(0, range - 8);
	}

	private static HudPayload.Arm arm(FireControl control, CombatArm arm, GridContext context, ShipEntity ship, long now, boolean traced, boolean reference) {
		WeaponCore core = arm.combat$core();
		WeaponDef def = core.def();
		WeaponCycle cycle = core.cycle();
		WeaponCycle.Spec spec = def.spec();
		long id = arm.combat$block().blockId();
		Obstacle obstacle = Obstacle.NONE;
		if (traced) {
			if (now % 10 < IDLE_TICKS || !OBSTACLES.containsKey(id)) {
				Vec3 from = context.toWorld(arm.combat$muzzle());
				Vec3 axis = context.toWorldDir(arm.combat$axis()).normalize();
				double known = loaded((ServerLevel) ship.level(), from, axis, def.range());
				CombatBridge.Hit hit = known <= 0 ? null
					: CombatBridge.trace(control.shots().scene(), from, from.add(axis.scale(known)), arm.combat$shooter(context, null), 1, true);
				if (OBSTACLES.size() > 4096) {
					OBSTACLES.clear();
				}
				OBSTACLES.put(id, switch (hit == null ? CombatBridge.Kind.LOST : hit.kind()) {
					// Le vaisseau du tireur est déjà exclu : une coque touchée est celle d'un autre.
					case SHIP -> new Obstacle((float) hit.point().distanceTo(from), true);
					case WORLD, ENTITY -> new Obstacle((float) hit.point().distanceTo(from), false);
					case NONE -> known < def.range() ? new Obstacle((float) (-2 - known), false) : Obstacle.NONE;
					case LOST -> new Obstacle(-2, false);
				});
			}
			obstacle = OBSTACLES.get(id);
		}
		long wait = cycle.seriesPause(spec, now);
		return new HudPayload.Arm(id, ship.getId(), arm.combat$block().gridPos(), Catalog.WEAPON_IDS.indexOf(core.weaponId()), core.groups(),
			core.state().ordinal(), (int) Math.round(100 * Math.min(1, cycle.charge() / spec.energyPerShotKj())), arm.combat$rounds(),
			spec.seriesSize() <= 0 ? -1 : Math.max(0, spec.seriesSize() - cycle.seriesShots()), (int) wait,
			spec.holdTicks() <= 0 ? 0 : Math.min(100, 100 * cycle.held(now) / spec.holdTicks()),
			(int) Math.round(100 * ModuleState.efficiency(arm.combat$block())), arm.combat$muzzle(), arm.combat$axis(), obstacle.distance(), obstacle.ship(), reference);
	}

	private static HudPayload.Target target(ServerLevel level, Designation designation, SeatSession session, Catalog.Computer computer) {
		Vec3 center = designation.center(level);
		if (center == null) {
			return null;
		}
		ShipEntity ship = designation.entity(level);
		Vec3 seat = Vec3.atCenterOf(session.seat());
		Vec3 own = WeaponGeometry.pointVelocity(session.context(), seat);
		int shield = -1;
		if (computer.shieldEstimate() && ship != null && ShieldBridge.leader(ship) != null) {
			ShieldGeneratorBlockEntity active = ShieldBridge.active(ship);
			shield = active == null ? 0 : 2 + shieldSteps(active.charge());
		}
		return new HudPayload.Target(ship == null ? -1 : ship.getId(), center, designation.velocity(level).subtract(own),
			(float) center.distanceTo(session.context().toWorld(seat)), shield);
	}

	/** Un repère pour l'arme de référence du groupe suivi, ou un par groupe et par vitesse de projectile avec le militaire. */
	private static List<HudPayload.Marker> markers(ServerLevel level, Domain domain, SeatSession session, Designation designation, Catalog.Computer computer,
		Map<Integer, CombatArm> references, long now) {
		List<HudPayload.Marker> markers = new ArrayList<>();
		Set<CombatArm> shown = new HashSet<>();
		// Même référence que la vitesse mesurée de la cible : celle du poste d'observation.
		Vec3 own = WeaponGeometry.pointVelocity(session.context(), Vec3.atCenterOf(session.seat()));
		ShipPrefs prefs = domain.prefs();
		List<Integer> order = new ArrayList<>();
		order.add(prefs.tracked());
		if (computer.leadLevel() >= 2) {
			for (int group : prefs.order()) {
				if (group != prefs.tracked()) {
					order.add(group);
				}
			}
		}
		for (int group : order) {
			CombatArm reference = references.get(group);
			if (reference == null) {
				continue;
			}
			List<CombatArm> candidates = new ArrayList<>(List.of(reference));
			if (computer.leadLevel() >= 2) {
				for (CombatArm arm : domain.arms()) {
					if ((arm.combat$core().groups() & 1 << group) != 0) {
						candidates.add(arm);
					}
				}
			}
			Set<Double> speeds = new HashSet<>();
			for (CombatArm arm : candidates) {
				WeaponDef def = arm.combat$core().def();
				GridContext context = arm.combat$block().gridContext();
				if (markers.size() >= HudPayload.MAX_MARKERS || !speeds.add(def.hitscan() ? -1 : def.speed()) || !shown.add(arm) || context == null
					|| !(context.ship().orElse(null) instanceof ShipEntity ship)) {
					continue;
				}
				Vec3 muzzle = context.toWorld(arm.combat$muzzle());
				Vec3 center = designation.center(level);
				WeaponCycle.Spec spec = def.spec();
				markers.add(new HudPayload.Marker(group, Catalog.WEAPON_IDS.indexOf(def.id()), ship.getId(), arm.combat$muzzle(),
					WeaponGeometry.pointVelocity(context, arm.combat$muzzle()).subtract(own), arm.combat$core().state().ordinal(),
					spec.holdTicks() - arm.combat$core().cycle().held(now), center == null || !designation.clear(level, muzzle, center, domain.root())));
			}
		}
		return markers;
	}

	private static float[] floats(double[] values) {
		float[] result = new float[values.length];
		for (int i = 0; i < values.length; i++) {
			result[i] = (float) values[i];
		}
		return result;
	}

	private static HudPayload.Power power(Domain domain, SeatSession session) {
		PowerView view = domain.power();
		PowerReport report = session.context().grid().power().lastReport();
		DeviceBlockEntity distributor = view.distributor() != null && view.distributor().isPowered() && !view.distributor().isRemoved()
			? view.distributor() : null;
		DeviceBlockEntity relay = CommandPost.relay(domain);
		boolean shedding = relay != null && relay.shedding();
		// Sans bloc de commande sur ce réseau, les mesures natives suffisent.
		return new HudPayload.Power((float) (1000 * report.generationAvailable()), (float) Math.max(view.demandKw(), 1000 * report.totalDemand()),
			(float) (1000 * report.totalSupplied()), (float) (1000 * report.storedMWh()), (float) (1000 * report.capacityMWh()),
			distributor == null ? -1 : distributor.profile(), distributor == null ? new float[5] : floats(distributor.weights()),
			distributor == null ? 0 : distributor.reserve(), distributor != null && distributor.latch.suspended(), domain.forced(),
			relay == null ? 0 : shedding ? 2 : 1, relay == null ? 0 : relay.orderIndex(), floats(view.shedDemand()), floats(view.shedCap()),
			floats(view.shedSupplied()), relay == null ? -1 : relay.shedder.waiting(relay.efficiency(), CombatConfig.catalog().relay().stableTicks()));
	}

	private static HudPayload.Shield shield(Domain domain, long now) {
		ShieldGeneratorBlockEntity leader = ShieldBridge.leader(domain.root());
		long lock = domain.prefs().disruption().nextAllowed() - now;
		int left = lock > 0 && lock < Integer.MAX_VALUE ? (int) lock : 0;
		return leader == null ? new HudPayload.Shield(0, 0, 0, left, false)
			: new HudPayload.Shield((float) leader.charge(), (float) leader.capacity(), (int) Math.max(0, ShieldBridge.pause(domain.root(), now)),
				left, ShieldBridge.active(domain.root()) != null);
	}

	private static HudPayload.Defense defense(Domain domain, long now) {
		int ready = 0;
		int rounds = 0;
		int mode = 0;
		Catalog.AntiEmp rules = CombatConfig.catalog().antiEmp();
		for (AntiEmpBlockEntity turret : domain.turrets()) {
			ready += turret.isWorking() && turret.charge() + 1e-6 >= rules.shotKj()
				&& turret.cycle().ready(now, rules.minIntervalTicks(), rules.magazine(), rules.reloadTicks()) ? 1 : 0;
			rounds += Math.max(0, turret.rounds());
			mode = turret.mode();
		}
		int modules = 0;
		long ticks = 0;
		for (SEBlockEntity block : blocks(domain)) {
			EmpState emp = ModuleState.of(block).emp();
			if (emp != null && emp.disabled(now)) {
				modules++;
				ticks = Math.max(ticks, emp.disabledUntil() - now);
			}
		}
		return new HudPayload.Defense(domain.turrets().size(), ready, rounds, mode, modules, (int) ticks);
	}

	// --- Avaries -----------------------------------------------------------------------------------------------------------------------------

	private record Weighted(double nominal, double current, int count) {
		Weighted add(double weight, double efficiency) {
			return new Weighted(nominal + weight, current + weight * efficiency, count + 1);
		}
	}

	public static void damage(ServerPlayer player, Domain domain) {
		if (ServerPlayNetworking.canSend(player, DamagePayload.TYPE)) {
			ServerPlayNetworking.send(player, damage(domain, domain.command(player), player.level().getGameTime()));
		}
	}

	public static DamagePayload damage(Domain domain, @Nullable SeatSession session, long now) {
		Map<String, Weighted> functions = new LinkedHashMap<>();
		List<DamagePayload.Unit> units = new ArrayList<>();
		for (SEBlockEntity block : blocks(domain)) {
			String function = function(block, session);
			if (function == null) {
				continue;
			}
			ModuleState module = ModuleState.of(block);
			double efficiency = module.stopped() || !block.isFunctional() ? 0 : module.efficiency();
			functions.merge(function, new Weighted(0, 0, 0).add(nominal(block), efficiency),
				(a, b) -> new Weighted(a.nominal() + b.nominal(), a.current() + b.current(), a.count() + 1));
			EmpState emp = module.emp();
			boolean electronic = emp != null && !emp.expired(CombatConfig.catalog().emp(), now);
			if ((module.integrity() < 0.9995 || electronic) && units.size() < DamagePayload.MAX) {
				units.add(new DamagePayload.Unit(block.terminalName(), block.gridPos(), (int) Math.round(100 * module.integrity()),
					(int) Math.round(100 * efficiency), emp == null ? 0 : ticks(emp.disabledUntil() - now), emp == null ? 0 : ticks(emp.immuneUntil() - now),
					emp == null ? 0 : (int) Math.round(emp.points(CombatConfig.catalog().emp(), now))));
			}
		}
		units.sort(Comparator.comparingInt(DamagePayload.Unit::efficiency).thenComparingInt(DamagePayload.Unit::integrity));
		List<DamagePayload.Function> list = new ArrayList<>();
		functions.forEach((key, value) -> list.add(new DamagePayload.Function(key, value.count(),
			(int) Math.round(100 * value.current() / Math.max(1e-9, value.nominal())))));
		return new DamagePayload(list, units);
	}

	private static int ticks(long value) {
		return (int) Math.clamp(value, 0, 100_000);
	}

	private static @Nullable String function(SEBlockEntity block, @Nullable SeatSession session) {
		return switch (block) {
			case ThrusterBlockEntity thruster -> "thrust_" + direction(thruster, session);
			case GyroscopeBlockEntity gyroscope -> "gyroscope";
			case ShieldGeneratorBlockEntity shield -> "shield";
			case AntiEmpBlockEntity turret -> "anti_emp";
			case DeviceBlockEntity device -> "electronics";
			case PowerProducer producer -> "production";
			case PowerStorage storage -> "battery";
			case SEBlockEntity other when other instanceof CombatArm || other instanceof com.spacecraft.combat.AbstractWeaponBlockEntity -> "weapons";
			case PowerConsumer consumer -> "other";
			default -> null;
		};
	}

	/** Sens de la poussée vu du poste, y compris pour un propulseur porté par une partie articulée. */
	private static String direction(ThrusterBlockEntity thruster, @Nullable SeatSession session) {
		Vector3d push = new Vector3d(thruster.nozzle().getOpposite().getUnitVec3().toVector3f());
		if (session != null && session.ship() != null && thruster.gridContext().ship().orElse(null) instanceof ShipEntity ship) {
			ship.getTransform().rotation().transform(push);
			session.ship().getTransform().rotation().transformInverse(push);
			SeatFrame.rotation(SeatFrame.orientation(session.context().getBlockState(session.seat())), new Quaterniond()).transformInverse(push);
		}
		return switch (Direction.getApproximateNearest(push.x, push.y, push.z)) {
			case NORTH -> "forward";
			case SOUTH -> "backward";
			case WEST -> "left";
			case EAST -> "right";
			case UP -> "up";
			case DOWN -> "down";
		};
	}

	private static double nominal(SEBlockEntity block) {
		return switch (block) {
			case ThrusterBlockEntity thruster -> thruster.definition().maxThrustN();
			case CombatArm arm -> arm.combat$core().def().spec().powerKw() / 1000;
			case PowerStorage storage -> storage.maxOutput();
			case PowerConsumer consumer -> Math.max(1e-6, consumer.maxDemand());
			default -> 1;
		};
	}
}
