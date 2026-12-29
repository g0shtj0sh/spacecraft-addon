package com.spacecraftcombat.module;

import com.spacecraft.combat.AbstractWeaponBlockEntity;
import com.spacecraftcombat.bridge.CombatBridge;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.ship.CockpitBlockEntity;
import com.spacecraft.content.blockentity.ship.GyroscopeBlockEntity;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.grid.power.PowerProducer;
import com.spacecraft.grid.power.PowerStorage;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import com.spacecraft.shield.ShieldGeneratorBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.combat.Impacts;
import com.spacecraftcombat.combat.Shot;
import com.spacecraftcombat.control.DeviceBlockEntity;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.power.CreativeGeneratorBlockEntity;
import com.spacecraftcombat.defense.AntiEmpBlockEntity;
import com.spacecraftcombat.sim.DamageMath;
import com.spacecraftcombat.sim.EmpState;
import com.spacecraftcombat.weapon.CombatArm;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Choix du module frappé par une impulsion (§ 6) : le plus proche, un seul, sans report sur un voisin. */
public final class EmpService {
	private static final Comparator<BlockPos> LOCAL = Comparator.<BlockPos>comparingInt(BlockPos::getX).thenComparingInt(BlockPos::getY)
		.thenComparingInt(BlockPos::getZ);

	private EmpService() {
	}

	/** Modules électroniques exposés à l'IEM ; la liste d'exclusions du serveur s'y ajoute. */
	public static boolean eligible(SEBlockEntity block) {
		if (block instanceof CockpitBlockEntity || block instanceof CreativeGeneratorBlockEntity || !BuildStage.isOperational(block.getBlockState())
			|| CombatConfig.options().empExcluded().contains(BuiltInRegistries.BLOCK.getKey(block.getBlockState().getBlock()).toString())) {
			return false;
		}
		return block instanceof PowerProducer || block instanceof PowerStorage || block instanceof ThrusterBlockEntity
			|| block instanceof GyroscopeBlockEntity || block instanceof AbstractWeaponBlockEntity || block instanceof CombatArm
			|| block instanceof ShieldGeneratorBlockEntity || block instanceof AntiEmpBlockEntity || block instanceof DeviceBlockEntity;
	}

	/** Rend null si aucun module admissible n'est à portée. */
	public static EmpState.@Nullable Result strike(ServerLevel level, Shot shot, CombatBridge.Hit hit) {
		ShipEntity ship = hit.ship();
		GridContext context = ship == null ? StaticGridManager.get(level).contextAt(hit.pos()) : ship.gridContext();
		if (context == null) {
			return null;
		}
		Vec3 at = ship == null ? hit.point() : ship.getTransform().toLocal(hit.point());
		double radius = shot.def.empRadius();
		Map<BlockPos, Double> modules = new HashMap<>();
		for (BlockPos cell : BlockPos.betweenClosed(Mth.floor(at.x - radius), Mth.floor(at.y - radius), Mth.floor(at.z - radius), Mth.floor(at.x + radius),
			Mth.floor(at.y + radius), Mth.floor(at.z + radius))) {
			double distance = DamageMath.distanceToCell(at.x, at.y, at.z, cell.getX(), cell.getY(), cell.getZ());
			if (distance > radius || ship == null && !level.isLoaded(cell)) {
				continue;
			}
			BlockState state = context.getBlockState(cell);
			if (state.isAir()) {
				continue;
			}
			BlockPos owner = MultiCellBlock.owner(context, cell.immutable());
			BlockEntity entity = context.getBlockEntity(owner);
			if (entity instanceof SEBlockEntity block && eligible(block)) {
				modules.merge(owner, distance, Math::min);
			}
		}
		BlockPos chosen = null;
		double best = Double.MAX_VALUE;
		for (Map.Entry<BlockPos, Double> entry : modules.entrySet()) {
			double distance = entry.getValue();
			if (distance < best - 1e-6 || Math.abs(distance - best) <= 1e-6 && LOCAL.compare(entry.getKey(), chosen) < 0) {
				best = distance;
				chosen = entry.getKey();
			}
		}
		if (chosen == null || !(context.getBlockEntity(chosen) instanceof SEBlockEntity block)) {
			return null;
		}
		if (!Impacts.allowedAt(level, shot.shooter, ship, chosen, block.getBlockState())) {
			return EmpState.Result.IGNORED;
		}
		return ModuleState.of(block).hitByEmp(shot.def.empPoints(), shot.id);
	}
}
