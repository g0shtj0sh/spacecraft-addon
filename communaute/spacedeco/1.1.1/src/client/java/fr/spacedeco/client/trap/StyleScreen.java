package fr.spacedeco.client.trap;

import fr.spacedeco.SpaceDeco;
import fr.spacedeco.client.ChoiceScreen;
import fr.spacedeco.trap.TrapBlock;
import fr.spacedeco.trap.TrapBlocks;
import fr.spacedeco.trap.TrapStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** Les seize styles d'une taille de trappe. Celui qu'on regarde s'ouvre à droite. */
public final class StyleScreen extends ChoiceScreen {
	/** Les vignettes : dix images en cinq colonnes. */
	private static final int IMAGES = 10, SHEET_W = IMAGE_W * 5, SHEET_H = IMAGE_H * 2, IMAGE_MS = 90, REST_MS = 600;
	/** La trappe montrée dans la palette pour chaque taille : la dernière qu'on a prise. */
	private static final TrapBlock[] FRONT = new TrapBlock[TrapBlocks.SIZES];

	public StyleScreen(Screen palette, InteractionHand hand, int size) {
		super(Component.translatable("gui.spacedeco.styles.title", size, size), palette, hand, TrapBlocks.ofSize(size), 4, 48, 37, front(size));
	}

	/** Celle que la palette montre pour cette taille. */
	public static TrapBlock front(int size) {
		TrapBlock front = FRONT[size - 1];
		return front == null ? TrapBlocks.get(TrapStyle.LENS, size) : front;
	}

	public static void front(@Nullable Block block) {
		if (block instanceof TrapBlock trap) {
			FRONT[trap.size - 1] = trap;
		}
	}

	@Override
	protected void chosen(Block block) {
		front(block);
	}

	/** Les vignettes ne restent pas en mémoire une fois le menu fermé. */
	@Override
	public void removed() {
		super.removed();
		for (TrapStyle style : TrapStyle.values()) {
			minecraft.getTextureManager().release(sheet(style));
		}
	}

	private static Identifier sheet(TrapStyle style) {
		return SpaceDeco.id("textures/gui/trap/" + style.getSerializedName() + ".png");
	}

	@Override
	protected void picture(GuiGraphicsExtractor g, Block block, int x, int y, int w, int h, boolean moving) {
		int image = moving ? image() : 0;
		g.blit(RenderPipelines.GUI_TEXTURED, sheet(((TrapBlock) block).style), x, y, image % 5 * IMAGE_W, image / 5 * IMAGE_H, w, h, IMAGE_W, IMAGE_H, SHEET_W, SHEET_H);
	}

	/** Elle s'ouvre, attend, se referme, attend. */
	private int image() {
		int run = (IMAGES - 1) * IMAGE_MS, at = watched() % (2 * (run + REST_MS));
		return at < run ? at / IMAGE_MS + 1 : at < run + REST_MS ? IMAGES - 1 : at < 2 * run + REST_MS ? (2 * run + REST_MS - at) / IMAGE_MS : 0;
	}
}
