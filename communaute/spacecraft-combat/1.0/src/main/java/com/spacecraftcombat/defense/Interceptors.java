package com.spacecraftcombat.defense;

import com.spacecraft.combat.Shooter;
import com.spacecraftcombat.bridge.CombatBridge;
import com.spacecraft.combat.WeaponGeometry;
import com.spacecraft.combat.WeaponRules;
import com.spacecraft.grid.GridContext;
import com.spacecraft.shield.ShieldGeneratorBlockEntity;
import com.spacecraftcombat.bridge.ShieldBridge;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.combat.Shot;
import com.spacecraftcombat.combat.ShotSystem;
import com.spacecraftcombat.control.Domain;
import com.spacecraftcombat.control.FireControl;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.net.CombatEffects;
import com.spacecraftcombat.sim.LeadSolver;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Défense anti-IEM (§ 6) : prévision des impulsions menaçantes, une réservation par impulsion et vaisseau, puis interception balayée. */
public final class Interceptors {
	/** Écart maximal entre un intercepteur et une impulsion au même instant. */
	private static final double CONTACT = 0.35;
	private static final double TICK = 0.05;

	private static final class Interceptor {
		private final long id;
		private final long target;
		private final Shooter shooter;
		private final Vec3 velocity;
		private Vec3 position;
		private double left;
		private double limit = -1;
		private boolean done;

		private Interceptor(long id, long target, Shooter shooter, Vec3 position, Vec3 velocity, double range) {
			this.id = id;
			this.target = target;
			this.shooter = shooter;
			this.position = position;
			this.velocity = velocity;
			this.left = range;
		}
	}

	private record Threat(Shot shot, Domain domain, double seconds, boolean covered) {
	}

	/** Une réservation : la tourelle qui répond à cette impulsion. */
	private record Order(long shot, AntiEmpBlockEntity turret) {
	}

	private final ServerLevel level;
	private final List<Interceptor> flying = new ArrayList<>();
	/** Premier tick de détection, par impulsion. */
	private final Map<Long, Long> seen = new HashMap<>();
	private final Map<Long, Order> orders = new HashMap<>();
	private final Set<Long> engaged = new HashSet<>();

	public Interceptors(ServerLevel level) {
		this.level = level;
	}

	public boolean busy() {
		return !flying.isEmpty();
	}

	public int flying() {
		return flying.size();
	}

	private ShotSystem system() {
		return FireControl.of(level).shots();
	}

	private static Catalog.AntiEmp rules() {
		return CombatConfig.catalog().antiEmp();
	}

	// --- Vol ----------------------------------------------------------------------------------------------------------------------------------

	private double limit(Interceptor one) {
		if (one.limit < 0) {
			Vec3 to = one.position.add(one.velocity.scale(TICK));
			double step = rules().speed() * TICK;
			double max = Math.min(1, one.left / step);
			CombatBridge.Hit hit = CombatBridge.trace(system().scene(), one.position, to, one.shooter, max, false);
			one.limit = hit.kind() == CombatBridge.Kind.NONE ? max
				: Math.min(max, hit.point().distanceTo(one.position) / one.position.distanceTo(to));
		}
		return one.limit;
	}

	/** Vrai si un intercepteur touche cette impulsion avant la fraction {@code until} du tick. À égalité avec la coque, la coque l'emporte. */
	public boolean meets(Shot shot, Vec3 from, Vec3 to, double until, boolean struck) {
		for (Interceptor one : flying) {
			if (one.done) {
				continue;
			}
			double limit = limit(one);
			Vec3 gap = from.subtract(one.position);
			Vec3 drift = to.subtract(from).subtract(one.velocity.scale(TICK));
			double a = drift.lengthSqr();
			double at = a < 1e-12 ? 0 : Math.clamp(-gap.dot(drift) / a, 0, 1);
			double end = Math.min(until, limit);
			double time = Math.min(at, end);
			if (gap.add(drift.scale(time)).lengthSqr() > CONTACT * CONTACT || struck && time >= until - 1e-9) {
				continue;
			}
			one.done = true;
			Vec3 point = from.add(to.subtract(from).scale(time));
			CombatEffects.intercepted(level, shot, one.id, point);
			return true;
		}
		return false;
	}

	public void step() {
		for (Interceptor one : flying) {
			if (one.done) {
				continue;
			}
			double limit = limit(one);
			double step = rules().speed() * TICK;
			one.position = one.position.add(one.velocity.scale(TICK * limit));
			one.left -= step * limit;
			one.limit = -1;
			if (limit < 1 - 1e-9 || one.left <= 1e-6) {
				// Raté ou arrêté par un obstacle : sans dégât, sans remboursement. L'impulsion redevient libre.
				one.done = true;
				engaged.remove(one.target);
			}
		}
		flying.removeIf(one -> one.done);
	}

	// --- Décision --------------------------------------------------------------------------------------------------------------------------------

	public void defend(Collection<Domain> domains, List<Shot> shots, boolean active) {
		long now = level.getGameTime();
		List<Shot> pulses = new ArrayList<>();
		Set<Long> alive = new HashSet<>();
		for (Shot shot : shots) {
			if (shot.def.empPoints() > 0 && !shot.done) {
				pulses.add(shot);
				alive.add(shot.id);
			}
		}
		seen.keySet().retainAll(alive);
		engaged.retainAll(alive);
		orders.keySet().retainAll(alive);
		orders.values().removeIf(order -> order.turret().isRemoved() || !order.turret().ready(now));
		for (Domain domain : domains) {
			if (domain.turrets().isEmpty()) {
				continue;
			}
			Set<AntiEmpBlockEntity> used = new HashSet<>();
			if (active && !pulses.isEmpty()) {
				answer(domain, pulses, now, used);
			}
			for (AntiEmpBlockEntity turret : domain.turrets()) {
				if (!used.contains(turret) && turret.isWorking()) {
					turret.turn(turret.axis());
				}
				turret.syncAim(level);
			}
		}
	}

	private void answer(Domain domain, List<Shot> pulses, long now, Set<AntiEmpBlockEntity> used) {
		List<Threat> threats = new ArrayList<>();
		boolean scan = now % rules().scanTicks() == 0;
		for (Shot shot : pulses) {
			if (scan || seen.containsKey(shot.id)) {
				Threat threat = threat(domain, shot);
				if (threat != null) {
					threats.add(threat);
				}
			}
		}
		threats.sort(Comparator.<Threat>comparingDouble(threat -> Math.round(threat.seconds() * 1e6)).thenComparing(Threat::covered)
			.thenComparingLong(threat -> threat.shot().id));
		for (Threat threat : threats) {
			if (engaged.contains(threat.shot().id)) {
				continue;
			}
			Order order = orders.get(threat.shot().id);
			AntiEmpBlockEntity turret = order != null && domain.turrets().contains(order.turret()) && !used.contains(order.turret())
				&& reachable(order.turret(), threat, false) ? order.turret() : choose(domain, threat, used, now);
			if (turret == null) {
				orders.remove(threat.shot().id);
				continue;
			}
			long first = seen.computeIfAbsent(threat.shot().id, key -> now);
			orders.put(threat.shot().id, new Order(threat.shot().id, turret));
			used.add(turret);
			engage(turret, threat, now - first >= rules().reactionTicks(), now);
		}
	}

	/** Impulsion hostile qui toucherait ce vaisseau sur sa trajectoire actuelle, ou null. */
	private @Nullable Threat threat(Domain domain, Shot shot) {
		ShipEntity root = domain.root();
		if (shot.shooter.excludes(root) || !WeaponRules.mayDamageShip(level, shot.shooter, root)) {
			// Un allié, ou un autre vaisseau du même propriétaire, reste une menace tant que le serveur laisse ses tirs faire effet.
			return null;
		}
		GridContext context = root.gridContext();
		if (context == null) {
			return null;
		}
		Vec3 hull = WeaponGeometry.pointVelocity(context, root.getTransform().toLocal(root.getWorldBounds().getCenter()));
		Vec3 relative = shot.velocity.subtract(hull);
		double seconds = (shot.def.range() - shot.travelled) / shot.def.speed();
		CombatBridge.Hit hit = CombatBridge.trace(system().scene(), shot.position, shot.position.add(relative.scale(seconds)),
			shot.shooter, 1, true);
		if (hit.kind() != CombatBridge.Kind.SHIP || ShieldBridge.root(hit.ship()) != root) {
			return null;
		}
		double time = hit.point().distanceTo(shot.position) / Math.max(1e-6, relative.length());
		return new Threat(shot, domain, time, covered(root, shot));
	}

	/** Un champ levé dont la charge survit à cette impulsion arrête déjà l'IEM. */
	private static boolean covered(ShipEntity root, Shot shot) {
		ShieldGeneratorBlockEntity shield = ShieldBridge.active(root);
		return shield != null && shield.charge() * shield.capacity() * shot.def.shieldMultiplier() > shot.def.damage() * 4;
	}

	private @Nullable AntiEmpBlockEntity choose(Domain domain, Threat threat, Set<AntiEmpBlockEntity> used, long now) {
		AntiEmpBlockEntity best = null;
		for (AntiEmpBlockEntity turret : domain.turrets()) {
			if (used.contains(turret) || !turret.ready(now) || threat.covered() && turret.mode() == AntiEmpBlockEntity.ECONOMY
				|| !reachable(turret, threat, true)) {
				continue;
			}
			if (best == null || turret.blockId() < best.blockId()) {
				best = turret;
			}
		}
		return best;
	}

	private record Solution(Vec3 grid, Vec3 world, Vec3 inherited, Vec3 muzzle, double seconds) {
	}

	private @Nullable Solution solve(AntiEmpBlockEntity turret, Shot shot) {
		GridContext context = turret.gridContext();
		if (context == null) {
			return null;
		}
		Vec3 inherited = WeaponGeometry.pointVelocity(context, turret.pivot());
		Vec3 muzzle = context.toWorld(turret.pivot());
		Vec3 world = null;
		double seconds = 0;
		// La bouche avance avec la visée : deux corrections suffisent pour un canon d'un bloc.
		for (int i = 0; i < 3; i++) {
			Vec3 r = shot.position.subtract(muzzle);
			Vec3 u = shot.velocity.subtract(inherited);
			seconds = LeadSolver.time(r.x, r.y, r.z, u.x, u.y, u.z, rules().speed());
			if (Double.isNaN(seconds)) {
				return null;
			}
			world = r.add(u.scale(seconds)).normalize();
			muzzle = context.toWorld(turret.muzzle(WeaponGeometry.toGridDir(context, world)));
		}
		return new Solution(WeaponGeometry.toGridDir(context, world).normalize(), world, inherited, muzzle, seconds);
	}

	private boolean reachable(AntiEmpBlockEntity turret, Threat threat, boolean sight) {
		Solution solution = solve(turret, threat.shot());
		if (solution == null || !turret.inCone(solution.grid()) || solution.seconds() * rules().speed() > rules().range()
			|| solution.seconds() >= threat.seconds()
			|| threat.shot().position.distanceTo(solution.muzzle()) > rules().range() + threat.shot().def.speed() * TICK) {
			return false;
		}
		return !sight || clear(turret, solution);
	}

	private boolean clear(AntiEmpBlockEntity turret, Solution solution) {
		Vec3 end = solution.muzzle().add(solution.world().scale(rules().speed() * solution.seconds()));
		return CombatBridge.trace(system().scene(), solution.muzzle(), end, turret.shooter(turret.gridContext()), 1, true).kind()
			== CombatBridge.Kind.NONE;
	}

	private void engage(AntiEmpBlockEntity turret, Threat threat, boolean reacted, long now) {
		Solution solution = solve(turret, threat.shot());
		if (solution == null || !turret.turn(solution.grid()) || !reacted || flying.size() >= CombatConfig.options().maxInterceptors()
			|| !clear(turret, solution) || !turret.spend(now)) {
			return;
		}
		long id = ShotSystem.newId();
		Vec3 velocity = solution.inherited().add(solution.world().scale(rules().speed()));
		flying.add(new Interceptor(id, threat.shot().id, turret.shooter(turret.gridContext()), solution.muzzle(), velocity, rules().range()));
		engaged.add(threat.shot().id);
		orders.remove(threat.shot().id);
		CombatEffects.interceptor(level, id, solution.muzzle(), velocity, rules().range());
		CombatEffects.recoil(level, turret);
	}
}
