package com.spacecraftcombat.power;

import com.spacecraftcombat.control.DeviceBlockEntity;
import org.jspecify.annotations.Nullable;

/** Mesures du dernier calcul du réseau, pour l'affichage. Puissances en kW, énergies en kWh. */
public record PowerView(double generationKw, double demandKw, double suppliedKw, double storedKwh, double capacityKwh, @Nullable DeviceBlockEntity distributor,
	@Nullable DeviceBlockEntity relay, double[] shedDemand, double[] shedCap, double[] shedSupplied) {
	private static final double[] NONE = new double[3];
	public static final PowerView EMPTY = new PowerView(0, 0, 0, 0, 0, null, null, NONE, NONE, NONE);
}
