package fr.spacecrash.wreck;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Une épave avant sa pose : des blocs rangés dans son propre repère.
 * Le nez regarde vers +X, le haut est +Y. L'air compte aussi : il vide l'intérieur.
 */
public final class Wreck {
	public enum Stage { COMPLETE, DAMAGED, PARTIAL, FRAME }

	/** Un bloc de l'épave. loot : la table de butin d'un conteneur, sinon null. */
	public record Part(BlockState state, Stage stage, @Nullable String loot) {
		public boolean isAir() {
			return state.isAir();
		}

		public Part with(Stage next) {
			return new Part(state, next, loot);
		}
	}

	public final String kind;
	public final Long2ObjectLinkedOpenHashMap<Part> parts = new Long2ObjectLinkedOpenHashMap<>();
	/** Les débris détachés, posés autour de l'épave au moment de la pose. */
	public final Long2ObjectLinkedOpenHashMap<Part> debris = new Long2ObjectLinkedOpenHashMap<>();
	/** Longueur de la coque, pour les épaves écrasées (le nez est en x = length - 1). */
	public int length;
	/** Les points d'impact, dans le repère de l'épave. */
	public final java.util.List<BlockPos> impacts = new java.util.ArrayList<>();

	public Wreck(String kind) {
		this.kind = kind;
	}

	public void put(int x, int y, int z, BlockState state) {
		put(x, y, z, state, Stage.COMPLETE, null);
	}

	public void put(int x, int y, int z, BlockState state, Stage stage, @Nullable String loot) {
		parts.put(BlockPos.asLong(x, y, z), new Part(state, stage, loot));
	}

	public void air(int x, int y, int z) {
		parts.put(BlockPos.asLong(x, y, z), new Part(Blocks.AIR.defaultBlockState(), Stage.COMPLETE, null));
	}

	/** Pose seulement là où il n'y a encore rien (ni bloc, ni air voulu). */
	public void putIfEmpty(int x, int y, int z, BlockState state) {
		parts.putIfAbsent(BlockPos.asLong(x, y, z), new Part(state, Stage.COMPLETE, null));
	}

	public @Nullable Part get(int x, int y, int z) {
		return parts.get(BlockPos.asLong(x, y, z));
	}

	public boolean solidAt(int x, int y, int z) {
		Part part = get(x, y, z);
		return part != null && !part.isAir();
	}

	public int solidCount() {
		int count = 0;
		for (Long2ObjectMap.Entry<Part> entry : parts.long2ObjectEntrySet()) {
			if (!entry.getValue().isAir()) {
				count++;
			}
		}
		return count;
	}
}
