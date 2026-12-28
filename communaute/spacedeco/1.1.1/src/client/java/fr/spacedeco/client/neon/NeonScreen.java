package fr.spacedeco.client.neon;

import static fr.spacedeco.neon.NeonShape.*;

import fr.spacedeco.SpaceDeco;
import fr.spacedeco.client.ChoiceScreen;
import fr.spacedeco.neon.Neon;
import fr.spacedeco.neon.NeonBlocks;
import fr.spacedeco.neon.NeonMount;
import fr.spacedeco.neon.NeonShape;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** Toutes les formes de néons d'une pose, rangées par famille. */
public final class NeonScreen extends ChoiceScreen {
	private static final int COLUMNS = 7, ICON = 32;
	/** Automatiques et angles, traits, arrondis, croisements, puis coins de pièce et enseignes : une famille par ligne. */
	private static final NeonShape[][] LINES = {
		{AUTO, AUTO_ROUND, CORNER, HALF_CORNER, TIP, EDGE_CORNER, SQUARE},
		{LINE, END, SHORT, DOUBLE, EDGE, DIAGONAL, DOT},
		{CURVE, CURVE_2, CURVE_3, U_TURN, WAVE, RING, RING_2},
		{CROSS, TEE, CROSS_ROUND, TEE_ROUND, X, STAR, ROUNDABOUT},
		{INNER, INNER_ROUND, OUTER, OUTER_ROUND, PLUG, SIGN_2, SIGN_3}};
	/** Le néon montré dans la palette pour chaque pose : le dernier qu'on a pris. */
	private static final Block[] FRONT = new Block[NeonMount.values().length];

	public NeonScreen(Screen palette, InteractionHand hand, NeonMount mount) {
		super(Component.translatable("gui.spacedeco.neons.title." + mount.id()), palette, hand, blocks(mount), COLUMNS, 33, 30, front(mount));
	}

	private static List<@Nullable Block> blocks(NeonMount mount) {
		List<@Nullable Block> blocks = new ArrayList<>();
		for (NeonShape[] line : LINES) {
			for (int i = 0; i < COLUMNS; i++) {
				blocks.add(i < line.length ? NeonBlocks.get(line[i], mount) : null);
			}
		}
		return blocks;
	}

	/** Celui que la palette montre pour cette pose. Au départ, celui qui se raccorde tout seul. */
	public static Block front(NeonMount mount) {
		Block front = FRONT[mount.ordinal()];
		return front == null ? NeonBlocks.get(AUTO_ROUND, mount) : front;
	}

	public static void front(@Nullable Block block) {
		if (block instanceof Neon neon) {
			FRONT[neon.mount().ordinal()] = block;
		}
	}

	@Override
	protected void chosen(Block block) {
		front(block);
	}

	@Override
	protected void picture(GuiGraphicsExtractor g, Block block, int x, int y, int w, int h, boolean moving) {
		Neon neon = (Neon) block;
		int size = h > ICON * 2 ? ICON * 2 : Math.min(w, h) - 1;
		g.blit(RenderPipelines.GUI_TEXTURED, SpaceDeco.id("textures/item/neon/" + neon.mount().id() + "_" + neon.shape().getSerializedName() + ".png"),
			x + (w - size) / 2, y + (h - size) / 2, 0, 0, size, size, ICON, ICON, ICON, ICON);
	}
}
