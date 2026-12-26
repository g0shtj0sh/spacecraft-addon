// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.client;

import com.spacecraft.client.render.connected.PaintView;
import com.spacecraft.client.render.connected.PaintedPart;
import com.spacecraft.paint.Paint;
import com.spacecraft.paint.PaintFinish;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Modèle d'un bloc de SpaceCraft, inchangé tant qu'il n'est pas peint. Peint, il donne la {@link PaintedPart} du mod : la couleur suit
 * alors le même chemin que celle des armures, dans le monde, à bord et dans l'aperçu d'un plan.
 */
public final class ModelePeignable implements BlockStateModel {
	private static final Direction[] FACES = Direction.values();

	private final BlockStateModel base;
	/** Quads par finition et, sauf standard, par parité de la position ; sans la couleur, appliquée à l'émission. */
	private final ConcurrentHashMap<Integer, Peint> cache = new ConcurrentHashMap<>();

	private record Peint(BlockStateModelPart part, List<BakedQuad>[] faces, int flags) {
	}

	ModelePeignable(BlockStateModel base) {
		this.base = base;
	}

	public PaintedPart peint(int paint, BlockPos pos) {
		PaintFinish finish = Paint.finish(paint);
		int parity = finish == PaintFinish.STANDARD ? 0 : pos.getX() & 1 | (pos.getY() & 1) << 1 | (pos.getZ() & 1) << 2;
		int key = finish.ordinal() << 3 | parity;
		Peint known = cache.get(key);
		if (known == null) {
			known = bake(finish, parity);
			cache.put(key, known);
		}
		return new PaintedPart(known.part(), known.faces(), known.flags(), 0xFF000000 | Paint.rgb(paint), false);
	}

	@SuppressWarnings("unchecked")
	private Peint bake(PaintFinish finish, int parity) {
		List<BlockStateModelPart> parts = new ArrayList<>();
		base.collectParts(RandomSource.create(42L), parts);
		List<BakedQuad>[] faces = new List[7];
		int flags = 0;
		for (int i = 0; i < 7; i++) {
			List<BakedQuad> quads = new ArrayList<>();
			for (BlockStateModelPart part : parts) {
				for (BakedQuad quad : part.getQuads(i == 6 ? null : FACES[i])) {
					Couches.add(quad, finish, parity, quads);
				}
			}
			for (BakedQuad quad : quads) {
				flags |= quad.materialInfo().flags();
			}
			faces[i] = List.copyOf(quads);
		}
		return new Peint(parts.getFirst(), faces, flags);
	}

	private static int paint(BlockAndTintGetter level, BlockPos pos) {
		PaintView view = level == BlockAndTintGetter.EMPTY ? null : PaintView.of(level);
		return view == null ? Paint.NONE : view.paint(pos);
	}

	@Override
	public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
		Predicate<@Nullable Direction> cullTest) {
		int paint = paint(level, pos);
		if (Paint.isPainted(paint)) {
			peint(paint, pos).emitQuads(emitter, cullTest);
		} else {
			base.emitQuads(emitter, level, pos, state, random, cullTest);
		}
	}

	@Override
	public @Nullable Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return Paint.isPainted(paint(level, pos)) ? null : base.createGeometryKey(level, pos, state, random);
	}

	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
		base.collectParts(random, output);
	}

	@Override
	public Material.Baked particleMaterial() {
		return base.particleMaterial();
	}

	@BakedQuad.MaterialFlags
	@Override
	public int materialFlags() {
		return base.materialFlags();
	}
}
