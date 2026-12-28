package fr.spacedeco.client.neon;

import com.spacecraft.client.render.connected.PaintView;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.paint.Paint;
import fr.spacedeco.neon.NeonBlocks;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Tout ce que les néons branchent chez le joueur : leur dessin et leurs couleurs. */
public final class Neons {
	/** La couleur d'un néon jamais peint. */
	private static final int DEFAULT = 0xFF2DE0FF;
	/** Rail, blanc, métal : le gris du métal, puis la part de couleur qu'il prend au tube tout proche. */
	private static final float[][] METALS = {{0.22F, 0.23F, 0.26F, 0.12F}, {0.62F, 0.62F, 0.62F, 0.24F}, {0.40F, 0.41F, 0.44F, 0.20F}};

	private Neons() {
	}

	public static void initialize() {
		NeonModel.register();
		ClientSigns.initialize();
		MenuScreens.register(NeonBlocks.SIGN_MENU, SignScreen::new);
		for (Block block : NeonBlocks.all()) {
			List<BlockTintSource> sources = new ArrayList<>(NeonMesh.MATTERS);
			for (int matter = 0; matter < NeonMesh.MATTERS; matter++) {
				sources.add(new Source(matter));
			}
			BlockColorRegistry.register(sources, block);
		}
	}

	private record Source(int matter) implements BlockTintSource {
		@Override
		public int color(BlockState state) {
			return tint(state, matter, Paint.NONE);
		}

		@Override
		public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
			PaintView view = PaintView.of(level);
			return tint(state, matter, view == null ? Paint.NONE : view.paint(pos));
		}
	}

	/** La couleur de la lumière sous cette peinture. */
	static int light(int paint) {
		return Paint.isPainted(paint) ? 0xFF000000 | Paint.rgb(paint) : DEFAULT;
	}

	/** La peinture ne colore que la lumière : le rail et les pattes gardent leur métal, avec un reflet du tube. */
	private static int tint(BlockState state, int matter, int paint) {
		BuildStage stage = BuildStage.of(state);
		int color = light(paint);
		if (matter >= NeonMesh.RAIL && matter <= NeonMesh.METAL) {
			float[] metal = METALS[matter - NeonMesh.RAIL];
			float near = stage == BuildStage.COMPLETE ? metal[3] / 255 : 0;
			return ARGB.colorFromFloat(1, metal[0] + ARGB.red(color) * near, metal[1] + ARGB.green(color) * near, metal[2] + ARGB.blue(color) * near);
		}
		if (matter == NeonMesh.CORE) {
			color = ARGB.color(255, bright(ARGB.red(color)), bright(ARGB.green(color)), bright(ARGB.blue(color)));
		}
		return switch (stage) {
			case PARTIAL -> ARGB.multiply(color, 0xFF565656);
			case DAMAGED -> ARGB.multiply(color, 0xFF9A9A9A);
			default -> color;
		};
	}

	/** Le cœur du tube tire vers le blanc. */
	private static int bright(int channel) {
		return Math.round(channel + (255 - channel) * 0.72F);
	}
}
