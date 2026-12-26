package com.spacecraftmobs.compat;

import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerNetwork;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.staticgrid.StaticGrid;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

/**
 * Branche l'établi d'arme sur un réseau électrique de SpaceCraft, le temps que son écran est ouvert.
 * Repères de SpaceCraft 0.3.0 : assembleur 80 kW, raffinerie 120 kW, panneau solaire 40 kW, batterie 40 kWh.
 */
public final class BenchPower implements PowerConsumer {
	/** En MW : écran allumé, puis fabrication en cours. */
	public static final double STANDBY = 0.001, WORKING = 0.1;
	private static final int VALID_TICKS = 2;

	private final Level level;
	private final Supplier<@Nullable PowerNetwork> source;
	private @Nullable PowerNetwork network;
	private boolean working;
	private double supplied;
	private long suppliedTick = Long.MIN_VALUE / 2, usedTick = Long.MIN_VALUE / 2;

	public BenchPower(Level level, Supplier<@Nullable PowerNetwork> source) {
		this.level = level;
		this.source = source;
	}

	/** Réseau d'une base au sol qui touche l'une des deux moitiés ; un réseau qui a une source passe avant les autres. */
	public static @Nullable PowerNetwork around(ServerLevel level, BlockPos... halves) {
		StaticGridManager grids = StaticGridManager.get(level);
		PowerNetwork found = null;

		for (BlockPos half : halves)
			for (Direction direction : Direction.values()) {
				StaticGrid grid = grids.gridAt(half.relative(direction));

				if (grid == null)
					continue;

				PowerNetwork power = grid.power();

				if (!power.producers().isEmpty() || !power.storages().isEmpty())
					return power;

				found = power;
			}

		return found;
	}

	public static PowerNetwork aboard(GridContext ship) {
		return ship.grid().power();
	}

	/** À chaque tick serveur : SpaceCraft refait ses réseaux quand un bloc change, il faut alors se rebrancher. */
	public void tick(boolean working) {
		this.working = working;
		usedTick = level.getGameTime();
		PowerNetwork now = source.get();

		if (now == network)
			return;

		disconnect();
		network = now;

		if (now != null)
			now.add(this);
	}

	public void disconnect() {
		if (network != null)
			network.remove(this);

		network = null;
		supplied = 0;
	}

	/** Part du courant demandé réellement reçue, de 0 à 1. */
	public double satisfaction() {
		return network != null && level.getGameTime() - suppliedTick <= VALID_TICKS ? supplied : 0;
	}

	@Override
	public PowerPriority priority() {
		return PowerPriority.FACTORY;
	}

	@Override
	public double demand() {
		return level.getGameTime() - usedTick > VALID_TICKS ? 0 : working ? WORKING : STANDBY;
	}

	@Override
	public double maxDemand() {
		return WORKING;
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		supplied = satisfaction;
		suppliedTick = level.getGameTime();
	}
}
