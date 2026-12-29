package com.spacecraftcombat.control;

import com.spacecraft.combat.Shooter;
import com.spacecraftcombat.bridge.CombatBridge;
import com.spacecraft.combat.WeaponSettings;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.shield.ShieldGeneratorBlockEntity;
import com.spacecraftcombat.bridge.ShieldBridge;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.combat.ShotSystem;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.data.WeaponDef;
import com.spacecraftcombat.defense.AntiEmpBlockEntity;
import com.spacecraftcombat.module.ModuleState;
import com.spacecraftcombat.net.CombatEffects;
import com.spacecraftcombat.net.EffectsPayload;
import com.spacecraftcombat.net.HudSender;
import com.spacecraftcombat.sim.GroupSequencer;
import com.spacecraftcombat.sim.WeaponCycle;
import com.spacecraftcombat.weapon.ArmState;
import com.spacecraftcombat.weapon.CombatArm;
import com.spacecraftcombat.weapon.WeaponCore;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Conduite de tir d'un niveau. Les blocs se signalent pendant leur tick ; tout est décidé une fois en fin de tick, après le calcul du
 * réseau électrique : avance des tirs, défense, puis départs.
 */
public final class FireControl {
	private static final Map<ServerLevel, FireControl> LEVELS = new HashMap<>();
	private static final int FORGET_TICKS = 200;

	private final ServerLevel level;
	private final ShotSystem shots;
	private final Map<UUID, Domain> domains = new LinkedHashMap<>();
	/** Armes posées sur une station : commande au bloc seulement. */
	private final List<CombatArm> stations = new ArrayList<>();

	private FireControl(ServerLevel level) {
		this.level = level;
		this.shots = new ShotSystem(level);
	}

	public static void initialize() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			FireControl control = LEVELS.get(level);
			if (control != null) {
				control.tick();
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LEVELS.clear());
	}

	public static FireControl of(ServerLevel level) {
		return LEVELS.computeIfAbsent(level, FireControl::new);
	}

	public static Domain domain(ServerLevel level, ShipEntity ship) {
		FireControl control = of(level);
		ShipEntity root = ShieldBridge.root(ship);
		Domain domain = control.domains.computeIfAbsent(root.getUUID(), key -> new Domain(level, root));
		domain.root = root;
		domain.seenTick = level.getGameTime();
		return domain;
	}

	/** Un bloc de l'addon encore en place s'inscrit pour ce tick. */
	public static void report(SEBlockEntity block) {
		if (!(block.getLevel() instanceof ServerLevel level) || block.gridContext() == null) {
			return;
		}
		if (block.gridContext().ship().orElse(null) instanceof ShipEntity ship) {
			Domain domain = domain(level, ship);
			switch (block) {
				case CombatArm arm -> domain.arms.add(arm);
				case AntiEmpBlockEntity turret -> domain.turrets.add(turret);
				case DeviceBlockEntity device -> domain.devices.add(device);
				default -> {
				}
			}
		} else if (block instanceof CombatArm arm) {
			of(level).stations.add(arm);
		} else if (block instanceof DeviceBlockEntity device) {
			device.select(false);
		}
	}

	public ShotSystem shots() {
		return shots;
	}

	public Collection<Domain> domains() {
		return domains.values();
	}

	private void tick() {
		boolean active = WeaponSettings.active(level.getServer());
		long now = level.getGameTime();
		shots.step();
		for (Domain domain : domains.values()) {
			domain.chooseComputer();
			domain.checkDesignations();
			domain.announce();
		}
		shots.interceptors().defend(domains.values(), shots.shots(), active);
		for (Domain domain : domains.values()) {
			fire(domain, domain.arms, active);
		}
		fire(null, stations, active);
		HudSender.send(level, this);
		CombatEffects.flush(level);
		stations.clear();
		domains.values().removeIf(domain -> now - domain.seenTick > FORGET_TICKS);
		for (Domain domain : domains.values()) {
			domain.arms.clear();
			domain.turrets.clear();
			domain.devices.clear();
		}
	}

	// --- Tir ------------------------------------------------------------------------------------------------------------------------------

	private record Subset(int group, int weapon) {
	}

	private record Waiting(List<CombatArm> ready, int[] count) {
	}

	private void fire(@Nullable Domain domain, List<CombatArm> arms, boolean active) {
		if (arms.isEmpty()) {
			return;
		}
		long now = level.getGameTime();
		ServerPlayer trigger = domain == null ? null : domain.trigger();
		if (trigger != null && !active) {
			CombatBridge.notifyDisabled(trigger);
		}
		Map<Subset, Waiting> sequences = new LinkedHashMap<>();
		// L'ordre stable du groupe est celui des identifiants de bloc, pas celui des ticks.
		List<CombatArm> sorted = new ArrayList<>(arms);
		sorted.sort(Comparator.comparingLong(arm -> arm.combat$block().blockId()));
		for (CombatArm arm : sorted) {
			SEBlockEntity block = arm.combat$block();
			GridContext context = block.gridContext();
			if (block.isRemoved() || context == null) {
				continue;
			}
			WeaponCore core = arm.combat$core();
			WeaponCycle cycle = core.cycle();
			WeaponCycle.Spec spec = core.def().spec();
			cycle.refreshSeries(spec, now);
			int leading = trigger == null ? -1 : domain.prefs().leading(core.groups());
			boolean own = arm.combat$wants();
			boolean wanted = own || leading >= 0;
			ArmState stop = blocked(arm, active, now);
			if (stop == null && wanted && !own && domain.prefs().has(ShipPrefs.AUTO) && !condition(domain, arm, context)) {
				stop = ArmState.CONDITION;
			}
			if (stop == ArmState.EMP && now % 10 == 0) {
				CombatEffects.arm(level, EffectsPayload.Kind.DOWN, arm, context, 0);
			}
			if (stop != null || !wanted) {
				cycle.cancelHold();
				cycle.settle(spec);
				core.state(stop != null ? stop : idle(core, now));
				if (own && stop != null && stop.bad()) {
					ServerPlayer pilot = arm.combat$pilot(context);
					if (stop == ArmState.DISABLED && pilot != null) {
						CombatBridge.notifyDisabled(pilot);
					}
					arm.combat$answered(false);
				}
				continue;
			}
			boolean ready = cycle.hold(spec, now);
			// Le maintien s'annonce par quarts : sa montée sonore se tait si le pilote lâche.
			int quarter = Math.max(1, spec.holdTicks() / 4), held = cycle.held(now) - 1;
			if (spec.holdTicks() > 0 && held >= 0 && held % quarter == 0 && held / quarter < 4) {
				CombatEffects.arm(level, EffectsPayload.Kind.HOLD, arm, context, held / quarter);
			}
			GroupSequencer.Mode mode = own ? GroupSequencer.Mode.SALVO : GroupSequencer.Mode.of(domain.prefs().mode(leading));
			if (mode == GroupSequencer.Mode.SALVO) {
				if (!ready || !shoot(domain, arm, context, own ? arm.combat$pilot(context) : trigger)) {
					cycle.settle(spec);
				}
			} else {
				Waiting waiting = sequences.computeIfAbsent(new Subset(leading, Catalog.WEAPON_IDS.indexOf(core.weaponId())),
					key -> new Waiting(new ArrayList<>(), new int[1]));
				waiting.count()[0]++;
				if (ready) {
					waiting.ready().add(arm);
				}
			}
			core.state(idle(core, now));
		}
		for (Map.Entry<Subset, Waiting> entry : sequences.entrySet()) {
			sequence(domain, entry.getKey(), entry.getValue(), trigger, now);
		}
	}

	private void sequence(Domain domain, Subset subset, Waiting waiting, @Nullable ServerPlayer trigger, long now) {
		if (waiting.ready().isEmpty()) {
			return;
		}
		WeaponCycle.Spec spec = waiting.ready().getFirst().combat$core().def().spec();
		double best = 0;
		for (CombatArm arm : waiting.ready()) {
			best = Math.max(best, ModuleState.efficiency(arm.combat$block()));
		}
		double interval = 20 / Math.max(1e-6, spec.sustained(spec.powerKw() * Math.max(0.01, best)));
		List<Long> last = waiting.ready().stream().map(arm -> arm.combat$core().cycle().lastShot()).toList();
		List<CombatArm> chosen = domain.sequencer(subset.group(), subset.weapon()).pick(
			GroupSequencer.Mode.of(domain.prefs().mode(subset.group())), waiting.ready(), last, waiting.count()[0], interval, now);
		for (CombatArm arm : waiting.ready()) {
			if (!chosen.contains(arm) || !shoot(domain, arm, arm.combat$block().gridContext(), trigger)) {
				arm.combat$core().cycle().settle(spec);
			}
			arm.combat$core().state(idle(arm.combat$core(), now));
		}
	}

	/** Raison qui interdit tout départ, ou null. */
	private static @Nullable ArmState blocked(CombatArm arm, boolean active, long now) {
		SEBlockEntity block = arm.combat$block();
		if (ModuleState.of(block).empDisabled()) {
			return ArmState.EMP;
		}
		if (!block.isWorking()) {
			return ArmState.OFFLINE;
		}
		if (!active) {
			return ArmState.DISABLED;
		}
		if (arm.combat$core().forbidden(now)) {
			return ArmState.FLEE;
		}
		return arm.combat$rounds() == 0 ? ArmState.NO_AMMO : null;
	}

	private static ArmState idle(WeaponCore core, long now) {
		return switch (core.cycle().phase(core.def().spec(), now)) {
			case HOLDING -> ArmState.HOLDING;
			case SERIES_PAUSE -> ArmState.SERIES;
			case READY -> ArmState.READY;
			case CHARGING -> core.cycle().charged(core.def().spec()) || core.receivedKw() > 0 ? ArmState.CHARGING
				: core.reserved(now) ? ArmState.RESERVE : ArmState.NO_POWER;
		};
	}

	/** Conditions facultatives : elles retiennent un tir de groupe, sans jamais en déclencher un. */
	private boolean condition(Domain domain, CombatArm arm, GridContext context) {
		Designation target = domain.designation();
		Vec3 center = target == null ? null : target.center(level);
		if (center == null || domain.computer() == null) {
			return true;
		}
		WeaponDef def = arm.combat$core().def();
		if (def.type().id().equals("plasma")) {
			return context.toWorld(arm.combat$muzzle()).distanceTo(center) <= def.range();
		}
		ShipEntity ship = target.entity(level);
		if (ship == null || !domain.computer().shieldEstimate()) {
			return true;
		}
		ShieldGeneratorBlockEntity shield = ShieldBridge.active(ship);
		return switch (def.type().id()) {
			case "ion" -> shield != null;
			case "emp" -> shield == null;
			// Le palier affiché, jamais la charge exacte : le seuil ne révèle rien de plus que la jauge.
			case "explosive" -> shield == null || HudSender.shieldSteps(shield.charge()) < 3;
			default -> true;
		};
	}

	/** Un départ : munition, énergie et projectile en une seule opération serveur. */
	private boolean shoot(@Nullable Domain domain, CombatArm arm, GridContext context, @Nullable ServerPlayer player) {
		WeaponCore core = arm.combat$core();
		WeaponDef def = core.def();
		if (!shots.hasCapacity(def) || !arm.combat$takeRound()) {
			return false;
		}
		core.cycle().shoot(def.spec(), level.getGameTime());
		arm.combat$block().setChanged();
		arm.combat$answered(true);
		Shooter shooter = arm.combat$shooter(context, player);
		shots.launch(context, def, arm.combat$block().gridPos(), arm.combat$breech(), arm.combat$muzzle(), arm.combat$axis(), shooter, domain == null ? null : domain.id());
		return true;
	}
}
