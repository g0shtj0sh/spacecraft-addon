package fr.spacedeco.client.trap;

import com.spacecraft.client.render.connected.PaintView;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.paint.Paint;
import fr.spacedeco.trap.TrapBlock;
import fr.spacedeco.trap.TrapBlocks;
import fr.spacedeco.trap.TrapPanel;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.state.BlockState;

/**
 * La couleur de chaque matière d'une trappe. Peinte, elle n'a plus qu'une couleur : la même en plus clair sur les détails, et le métal.
 * Mêmes calculs que {@code teintes} dans art/trappes.py.
 */
final class TrapTints {
	private static final float[] WHITE = {212, 212, 206}, ORANGE = {238, 158, 34}, RED = {204, 52, 44}, CYAN = {74, 214, 216};
	/** Le voyant pendant qu'elle bouge et tant qu'elle est ouverte. */
	private static final int WAITING = 0xFFFFC458;

	/** Teinte des finitions : la couleur du pistolet telle quelle, comme sur les blocs de SpaceCraft. */
	static final int FINISH = TrapMesh.MATTERS, COUNT = FINISH + 1;

	private TrapTints() {
	}

	static void init() {
		for (TrapBlock block : TrapBlocks.all()) {
			List<BlockTintSource> sources = new ArrayList<>(COUNT);
			for (int matter = 0; matter < COUNT; matter++) {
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

	static int tint(BlockState state, int matter, int paint) {
		int color = state.getBlock() instanceof TrapBlock block
			? color(block, matter, paint, state.getValue(TrapBlock.PANEL) == TrapPanel.CLOSED) : -1;
		return switch (BuildStage.of(state)) {
			// Pas fini : la tôle est encore brute et sombre. Abîmée : noircie par la fumée.
			case PARTIAL -> ARGB.multiply(color, 0xFF7E848E);
			case DAMAGED -> ARGB.multiply(color, 0xFFA08C80);
			default -> color;
		};
	}

	private static int color(TrapBlock block, int matter, int paint, boolean closed) {
		if (matter == TrapMesh.METAL || matter == TrapMesh.GLASS) {
			return -1;
		}
		if (matter == FINISH) {
			return Paint.isPainted(paint) ? 0xFF000000 | Paint.rgb(paint) : -1;
		}
		TrapMesh mesh = TrapMesh.of(block);
		if (matter == TrapMesh.LAMP) {
			return closed ? 0xFF000000 | mesh.lamp : WAITING;
		}
		float panel = mesh.panelShade / 255F;
		if (!Paint.isPainted(paint)) {
			return switch (matter) {
				case TrapMesh.PLATE -> pack(WHITE, 1 / 0.83F);
				case TrapMesh.PANEL -> pack(new float[] {ARGB.red(mesh.panelColor), ARGB.green(mesh.panelColor), ARGB.blue(mesh.panelColor)}, 1 / panel);
				case TrapMesh.ACCENT -> pack(ORANGE, 1 / 0.85F);
				case TrapMesh.RED -> pack(RED, 1 / 0.78F);
				default -> pack(CYAN, 1 / 0.85F);
			};
		}
		int rgb = Paint.rgb(paint);
		float[] full = {ARGB.red(rgb) * 0.94F, ARGB.green(rgb) * 0.94F, ARGB.blue(rgb) * 0.94F}, light = new float[3], glow = new float[3];
		for (int i = 0; i < 3; i++) {
			float plain = full[i] / 0.94F;
			light[i] = (plain * 0.55F + 114.75F) * 0.92F;
			glow[i] = plain * 0.3F + 178.5F;
		}
		return switch (matter) {
			case TrapMesh.PLATE -> strong(full, 0.83F);
			case TrapMesh.PANEL -> strong(full, panel);
			case TrapMesh.ACCENT -> strong(light, 0.85F);
			case TrapMesh.RED -> strong(light, 0.78F);
			default -> pack(glow, 1);
		};
	}

	/** Compense la clarté de la texture, sans dépasser le blanc ni changer de couleur. */
	private static int strong(float[] c, float shade) {
		return pack(c, Math.min(1 / shade, 255 / Math.max(1, Math.max(c[0], Math.max(c[1], c[2])))));
	}

	private static int pack(float[] c, float by) {
		return ARGB.color(255, Math.clamp(Math.round(c[0] * by), 0, 255), Math.clamp(Math.round(c[1] * by), 0, 255), Math.clamp(Math.round(c[2] * by), 0, 255));
	}
}
