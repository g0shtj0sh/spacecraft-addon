package fr.spaceguide;

import com.spacecraft.client.render.connected.PaintView;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

/** Un groupe de blocs d'une scène, vu comme un petit monde : c'est ce qu'il faut à SpaceCraft pour raccorder et peindre ses armures. */
final class SceneLevel implements BlockAndTintGetter, PaintView {
	private static @Nullable Guide lastGuide;
	private static double lastTime;
	private static final Map<String, SceneLevel> READY = new HashMap<>();

	private final Map<BlockPos, BlockState> cells = new HashMap<>();
	private final Map<BlockPos, Integer> paints = new HashMap<>();

	/** Les blocs du groupe à cet instant ; un bloc qui arrive encore ne cache pas ses voisins. */
	static SceneLevel of(Guide guide, String group, double time) {
		if (guide != lastGuide || time != lastTime) {
			READY.clear();
			lastGuide = guide;
			lastTime = time;
		}
		return READY.computeIfAbsent(group, name -> {
			SceneLevel level = new SceneLevel();
			for (Guide.Solid s : guide.solids) {
				if (s.group().equals(name) && time >= s.start() + (s.drop() ? 0.35 : 0.0) && time < s.end()) {
					BlockPos at = BlockPos.containing(s.x() + 0.01, s.y() + 0.01, s.z() + 0.01);
					level.cells.put(at, s.state());
				}
				if (s.group().equals(name) && s.paint() != 0 && time >= s.start() && time < s.end()) {
					level.paints.put(BlockPos.containing(s.x() + 0.01, s.y() + 0.01, s.z() + 0.01), s.paint());
				}
			}
			return level;
		});
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		return cells.getOrDefault(pos, Blocks.AIR.defaultBlockState());
	}

	@Override
	public int paint(BlockPos pos) {
		return paints.getOrDefault(pos, 0);
	}

	@Override
	public boolean painted() {
		return !paints.isEmpty();
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return getBlockState(pos).getFluidState();
	}

	@Override
	public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
		return null;
	}

	@Override
	public LevelLightEngine getLightEngine() {
		return LevelLightEngine.EMPTY;
	}

	@Override
	public CardinalLighting cardinalLighting() {
		return CardinalLighting.DEFAULT;
	}

	@Override
	public int getBlockTint(BlockPos pos, ColorResolver color) {
		return -1;
	}

	@Override
	public int getHeight() {
		return 256;
	}

	@Override
	public int getMinY() {
		return -128;
	}
}
