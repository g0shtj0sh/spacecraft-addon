package com.spacecraftmobs;

import com.spacecraftmobs.compat.Hulls;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

/** Ce que rapporte chaque bloc de vaisseau mangé, en « blocs » (armure légère = 1). */
public final class HullFood {
	/** Total à atteindre pour qu'un jeune devienne évolué. */
	public static final int EVOLVE_AT = 50;
	public static final int HEAVY_ARMOR = 5;
	/** Plus gros gain pour un seul bloc. */
	public static final int MAX = 10;

	private HullFood() {}

	/**
	 * Armure lourde : 5, ses formes (pentes, coins…) en proportion. Les autres blocs du mod : 1 par tranche de 200 PV
	 * (vitre 1, poste 2, raffinerie 3, propulseur 4, grand réacteur 10). Blocs Minecraft : 1.
	 */
	public static int value(BlockState state) {
		float points = Hulls.maxIntegrity(state);

		if (points <= 0)
			return 1;

		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());

		if (id.getPath().startsWith("heavy_armor"))
			return Math.clamp(Math.round(HEAVY_ARMOR * points / 660f), 1, HEAVY_ARMOR);

		return Math.clamp(Math.round(points / 200f), 1, MAX);
	}
}
