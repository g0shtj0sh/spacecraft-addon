package com.spacecraftcombat.combat;

import com.spacecraft.combat.Shooter;
import com.spacecraftcombat.bridge.CombatBridge;
import com.spacecraft.combat.VanillaBlockDamage;
import com.spacecraft.combat.WeaponBlasts;
import com.spacecraft.combat.WeaponRules;
import com.spacecraft.combat.WeaponSettings;
import com.spacecraft.content.block.Constructible;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ConstructionRules;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.ConstructionSettings;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import com.spacecraft.registry.ModDamageTypes;
import com.spacecraftcombat.bridge.ShieldBridge;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.interact.ShipBlockGetter;
import com.spacecraft.ship.interact.ShipProtection;
import com.spacecraft.ship.storage.ShipBlockStorage;
import com.spacecraftcombat.control.Domain;
import com.spacecraftcombat.control.FireControl;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.module.EmpService;
import com.spacecraftcombat.net.CombatEffects;
import com.spacecraftcombat.net.CombatEffects.Result;
import com.spacecraftcombat.sim.DamageMath;
import com.spacecraftcombat.sim.EmpState;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Résolution des impacts typés (§ 5 et § 6). Le contexte vient du projectile : aucune variable globale « dernière arme ». */
public final class Impacts {
	private Impacts() {
	}

	static void resolve(ServerLevel level, ShotSystem system, Shot shot, CombatBridge.Hit hit, Vec3 to) {
		if (shot.def.explosive()) {
			explode(level, shot, hit);
		} else if (shot.def.maxBlocks() > 1 && hit.kind() != CombatBridge.Kind.ENTITY) {
			pierce(level, system, shot, hit, to);
		} else {
			direct(level, shot, hit);
		}
	}

	// --- Impact direct ------------------------------------------------------------------------------------------------------

	private static void direct(ServerLevel level, Shot shot, CombatBridge.Hit hit) {
		if (hit.kind() == CombatBridge.Kind.ENTITY) {
			hurt(level, shot, hit.entity(), shot.def.damage());
			CombatEffects.impact(level, shot, hit.point(), Result.ENTITY);
			return;
		}
		if (!allowed(level, shot.shooter, hit)) {
			CombatEffects.impact(level, shot, hit.point(), Result.DENIED);
			return;
		}
		ShipEntity ship = hit.ship();
		boolean shielded = ship != null && ShieldBridge.active(ship) != null;
		double left = ship == null ? shot.def.damage() : absorb(ship, shot, shot.def.damage(), hit);
		if (shot.def.disrupts() && shielded && left < shot.def.damage() && ShieldBridge.active(ship) != null) {
			disrupt(level, ship);
		}
		if (shot.def.empPoints() > 0) {
			Result result = Result.SHIELD;
			if (!shielded) {
				EmpState.Result emp = EmpService.strike(level, shot, hit);
				result = emp == null ? Result.HULL : switch (emp) {
					case IGNORED -> Result.EMP_IGNORED;
					case CHARGED -> Result.EMP_CHARGED;
					case DISABLED -> Result.EMP_DISABLED;
				};
			}
			CombatEffects.impact(level, shot, hit.point(), result);
			return;
		}
		double points = left * shot.def.hullMultiplier();
		if (points > 0) {
			damage(level, shot.shooter, hit.ship(), hit.pos(), hit.state(), points, null);
		}
		CombatEffects.impact(level, shot, hit.point(), shielded && left <= 0 ? Result.SHIELD : Result.HULL);
	}

	private static double absorb(ShipEntity ship, Shot shot, double damage, CombatBridge.Hit hit) {
		Vec3 local = ship.getTransform().toLocal(hit.point());
		return ShieldBridge.absorb(ship, damage, shot.def.shieldMultiplier(), local.x, local.y, local.z);
	}

	private static void disrupt(ServerLevel level, ShipEntity ship) {
		Catalog.Disruption rules = CombatConfig.catalog().disruption();
		Domain domain = FireControl.domain(level, ship);
		long now = level.getGameTime();
		if (domain.prefs().disruption().apply(now, rules.pauseTicks(), rules.cooldownTicks())) {
			domain.changed();
			ShieldBridge.delay(ship, domain.prefs().disruption().resumeAt());
		}
	}

	/** Règles natives avant toute absorption : un impact interdit ne coûte rien au champ et ne cause aucune panne. */
	private static boolean allowed(ServerLevel level, Shooter shooter, CombatBridge.Hit hit) {
		return allowedAt(level, shooter, hit.ship(), hit.pos(), hit.state());
	}

	public static boolean allowedAt(ServerLevel level, Shooter shooter, @Nullable ShipEntity ship, BlockPos pos, BlockState state) {
		boolean grid = Constructible.is(state);
		if (grid && !WeaponSettings.damageShips || !grid && !VanillaBlockDamage.enabled(level)) {
			return false;
		}
		if (ship != null) {
			return grid ? WeaponRules.mayDamageShipBlock(level, shooter, ship, pos)
				: !VanillaBlockDamage.immune(state, new ShipBlockGetter(ship.getStorage()), pos)
					&& WeaponRules.mayDamageVanillaShipBlock(level, shooter, ship, pos);
		}
		return grid ? WeaponRules.mayDamageWorldBlock(level, shooter, pos, StaticGridManager.get(level).gridAt(pos))
			: !VanillaBlockDamage.immune(state, level, pos) && WeaponRules.mayDamageVanillaWorldBlock(level, shooter, pos);
	}

	/** Applique des PV physiques déjà multipliés, sans nouvelle absorption. Vrai si le bloc cède. */
	private static boolean damage(ServerLevel level, Shooter shooter, @Nullable ShipEntity ship, BlockPos pos, BlockState state, double points,
		WeaponBlasts.@Nullable Chain chain) {
		if (Constructible.is(state)) {
			GridContext context = ship == null ? StaticGridManager.get(level).contextAt(pos) : ship.gridContext();
			if (context == null) {
				return false;
			}
			ConstructionRules.DamageResult result = WeaponBlasts.damage(level, context, pos, (float) points, ConstructionSettings.destroySalvageRatio,
				shooter, chain);
			return result != null && result.destroyed();
		}
		double before = integrity(level, ship, pos, state);
		if (ship == null) {
			VanillaBlockDamage.damageWorld(level, pos, state, (float) points, shooter);
		} else {
			VanillaBlockDamage.damageShip(level, ship, pos, state, (float) points, shooter);
		}
		return points + 1e-4 >= before;
	}

	private static double integrity(ServerLevel level, @Nullable ShipEntity ship, BlockPos pos, BlockState state) {
		if (Constructible.is(state)) {
			GridContext context = ship == null ? StaticGridManager.get(level).contextAt(pos) : ship.gridContext();
			ConstructionState entry = context == null ? null : ConstructionService.read(context, MultiCellBlock.owner(context, pos));
			return entry == null ? Double.POSITIVE_INFINITY : entry.integrity();
		}
		return ship == null ? VanillaBlockDamage.resistance(state, level, pos) - VanillaBlockDamage.worldPoints(level, pos)
			: VanillaBlockDamage.shipResistance(state, new ShipBlockGetter(ship.getStorage()), pos) - VanillaBlockDamage.shipPoints(level, ship, pos);
	}

	private static void hurt(ServerLevel level, Shot shot, @Nullable Entity entity, double damage) {
		double amount = damage * shot.def.hullMultiplier() * CombatConfig.options().playerDamageScale();
		if (entity == null || amount <= 0 || !WeaponRules.mayHurt(level, shot.shooter, entity)) {
			return;
		}
		DamageSource source = level.damageSources().source(shot.def.explosive() ? ModDamageTypes.MISSILE : ModDamageTypes.BULLET, null,
			shot.shooter.attacker(level));
		entity.hurtServer(level, source, (float) amount);
	}

	// --- Railgun ---------------------------------------------------------------------------------------------------------------

	private static void pierce(ServerLevel level, ShotSystem system, Shot shot, CombatBridge.Hit first, Vec3 to) {
		CombatBridge.Hit hit = first;
		double budget = shot.def.damage();
		boolean physical = false;
		Set<UUID> domains = new HashSet<>();
		double mC = shot.def.hullMultiplier();
		// Le trajet restant du projectile, y compris au-delà de ce tick, dans la limite de sa portée.
		Vec3 end = first.point().add(shot.velocity.normalize().scale(Math.max(0, shot.def.range() - shot.travelled)));
		for (int count = 0; count < shot.def.maxBlocks() && budget > 1e-6; count++) {
			if (hit.kind() == CombatBridge.Kind.ENTITY) {
				hurt(level, shot, hit.entity(), physical ? budget / mC : budget);
				CombatEffects.impact(level, shot, hit.point(), Result.ENTITY);
				return;
			}
			if (hit.kind() != CombatBridge.Kind.SHIP && hit.kind() != CombatBridge.Kind.WORLD) {
				return;
			}
			if (!allowed(level, shot.shooter, hit)) {
				CombatEffects.impact(level, shot, hit.point(), Result.DENIED);
				return;
			}
			ShipEntity ship = hit.ship();
			if (ship != null && domains.add(ShieldBridge.root(ship).getUUID()) && ShieldBridge.active(ship) != null) {
				double raw = physical ? budget / mC : budget;
				double left = absorb(ship, shot, raw, hit);
				budget = physical ? left * mC : left;
				if (left <= 0) {
					CombatEffects.impact(level, shot, hit.point(), Result.SHIELD);
					return;
				}
			}
			if (!physical) {
				budget *= mC;
				physical = true;
			}
			double integrity = integrity(level, ship, hit.pos(), hit.state());
			boolean broken = damage(level, shot.shooter, ship, hit.pos(), hit.state(), budget, null);
			CombatEffects.impact(level, shot, hit.point(), Result.HULL);
			if (!broken) {
				return;
			}
			budget -= integrity;
			Vec3 next = leave(ship, hit.pos(), hit.point(), end);
			if (next == null) {
				return;
			}
			hit = CombatBridge.trace(system.scene(), next, end, shot.shooter, 1, true);
		}
	}

	/** Dernier point dans la case détruite, juste avant sa sortie : le bloc collé derrière est ainsi abordé par sa face. Null si le trajet s'y termine. */
	private static @Nullable Vec3 leave(@Nullable ShipEntity ship, BlockPos pos, Vec3 from, Vec3 to) {
		double length = from.distanceTo(to);
		Vec3 dir = to.subtract(from).normalize();
		boolean inside = false;
		Vec3 last = from;
		for (double d = 0; d < Math.min(length, 2.5); d += 0.02) {
			Vec3 world = from.add(dir.scale(d));
			Vec3 local = ship == null ? world : ship.getTransform().toLocal(world);
			boolean in = BlockPos.containing(local).equals(pos);
			if (inside && !in || !inside && !in && d > 0.3) {
				return last;
			}
			inside |= in;
			last = world;
		}
		return null;
	}

	// --- Explosions ----------------------------------------------------------------------------------------------------------

	private record Target(@Nullable ShipEntity ship, BlockPos pos, double raw) {
	}

	private static void explode(ServerLevel level, Shot shot, CombatBridge.Hit hit) {
		Vec3 center = hit.point();
		double radius = shot.def.blastRadius();
		Shooter shooter = shot.shooter;
		WeaponBlasts.Chain chain = new WeaponBlasts.Chain(shooter);
		boolean vanilla = VanillaBlockDamage.enabled(level);
		Map<UUID, List<Target>> domains = new LinkedHashMap<>();
		if (WeaponSettings.damageShips) {
			AABB zone = new AABB(center, center).inflate(radius);
			for (ShipEntity ship : List.copyOf(ShipManager.get(level).intersecting(zone))) {
				if (!ship.isRemoved() && !ship.isUnreadable() && WeaponRules.mayDamageShip(level, shooter, ship)) {
					List<Target> found = shipTargets(level, shot, ship, center, radius, vanilla);
					if (!found.isEmpty()) {
						domains.computeIfAbsent(ShieldBridge.root(ship).getUUID(), key -> new ArrayList<>()).addAll(found);
					}
				}
			}
		}
		boolean shielded = false;
		for (List<Target> targets : domains.values()) {
			double max = 0;
			ShipEntity ship = targets.getFirst().ship();
			for (Target target : targets) {
				if (target.raw() > max) {
					max = target.raw();
					ship = target.ship();
				}
			}
			// Une seule absorption du souffle maximal par explosion et par domaine.
			Vec3 local = ship.getTransform().toLocal(center);
			double left = ShieldBridge.absorb(ship, max, shot.def.shieldMultiplier(), local.x, local.y, local.z);
			shielded |= left < max;
			double factor = left / max * shot.def.hullMultiplier();
			if (factor <= 0) {
				continue;
			}
			for (Target target : targets) {
				BlockState state = target.ship().getStorage().getBlockState(target.pos());
				if (!state.isAir()) {
					damage(level, shooter, target.ship(), target.pos(), state, target.raw() * factor, chain);
				}
			}
		}
		for (Target target : worldTargets(level, shot, center, radius, vanilla)) {
			BlockState state = level.getBlockState(target.pos());
			if (!state.isAir()) {
				damage(level, shooter, null, target.pos(), state, target.raw() * shot.def.hullMultiplier(), chain);
			}
		}
		for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius))) {
			hurt(level, shot, entity, DamageMath.blast(shot.def.damage(), Math.sqrt(entity.getBoundingBox().distanceToSqr(center)), radius));
		}
		CombatEffects.impact(level, shot, center, shielded ? Result.SHIELD : Result.HULL);
	}

	private static List<Target> shipTargets(ServerLevel level, Shot shot, ShipEntity ship, Vec3 center, double radius, boolean vanilla) {
		ShipBlockStorage storage = ship.getStorage();
		BoundingBox bounds = storage.bounds();
		if (bounds == null || ship.gridContext() == null) {
			return List.of();
		}
		Vec3 local = ship.getTransform().toLocal(center);
		List<BlockPos> cells = new ArrayList<>();
		List<Float> amounts = new ArrayList<>();
		for (int x = Math.max(bounds.minX(), Mth.floor(local.x - radius)); x <= Math.min(bounds.maxX(), Mth.floor(local.x + radius)); x++) {
			for (int y = Math.max(bounds.minY(), Mth.floor(local.y - radius)); y <= Math.min(bounds.maxY(), Mth.floor(local.y + radius)); y++) {
				for (int z = Math.max(bounds.minZ(), Mth.floor(local.z - radius)); z <= Math.min(bounds.maxZ(), Mth.floor(local.z + radius)); z++) {
					BlockState state = storage.getBlockState(x, y, z);
					if (!state.isAir() && (vanilla || Constructible.is(state))) {
						add(cells, amounts, new BlockPos(x, y, z), local, shot, radius);
					}
				}
			}
		}
		MultiCellBlock.mergeByOwner(cells, amounts, storage::getBlockState);
		List<Target> targets = new ArrayList<>();
		for (int i = 0; i < cells.size(); i++) {
			BlockPos pos = cells.get(i);
			if (shot.shooter.mayBreakAt(level, ShipProtection.worldPos(ship, pos))
				&& allowedAt(level, shot.shooter, ship, pos, storage.getBlockState(pos))) {
				targets.add(new Target(ship, pos, amounts.get(i)));
			}
		}
		return targets;
	}

	private static void add(List<BlockPos> cells, List<Float> amounts, BlockPos pos, Vec3 center, Shot shot, double radius) {
		double raw = DamageMath.blast(shot.def.damage(), DamageMath.distanceToCell(center.x, center.y, center.z, pos.getX(), pos.getY(), pos.getZ()), radius);
		if (raw > 0) {
			cells.add(pos);
			amounts.add((float) raw);
		}
	}

	private static List<Target> worldTargets(ServerLevel level, Shot shot, Vec3 center, double radius, boolean vanilla) {
		List<BlockPos> cells = new ArrayList<>();
		List<Float> amounts = new ArrayList<>();
		for (int x = Mth.floor(center.x - radius); x <= Mth.floor(center.x + radius); x++) {
			for (int z = Mth.floor(center.z - radius); z <= Mth.floor(center.z + radius); z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
				if (chunk == null) {
					continue;
				}
				for (int y = Math.max(level.getMinY(), Mth.floor(center.y - radius)); y <= Math.min(level.getMaxY(), Mth.floor(center.y + radius)); y++) {
					BlockPos pos = new BlockPos(x, y, z);
					BlockState state = chunk.getBlockState(pos);
					if (!state.isAir() && (vanilla || Constructible.is(state))) {
						add(cells, amounts, pos, center, shot, radius);
					}
				}
			}
		}
		MultiCellBlock.mergeByOwner(cells, amounts, level::getBlockState);
		List<Target> targets = new ArrayList<>();
		for (int i = 0; i < cells.size(); i++) {
			BlockPos pos = cells.get(i);
			if (allowedAt(level, shot.shooter, null, pos, level.getBlockState(pos))) {
				targets.add(new Target(null, pos, amounts.get(i)));
			}
		}
		return targets;
	}
}
