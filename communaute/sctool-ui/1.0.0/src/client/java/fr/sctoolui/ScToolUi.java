package fr.sctoolui;

import com.spacecraft.client.construction.ConstructionPaletteScreen;
import com.spacecraft.content.item.ConstructionToolItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

public final class ScToolUi implements ClientModInitializer {
	/** Le menu d'origine demandé exprès, avec le bouton du titre. */
	private static @Nullable Screen wanted;

	/** Le menu d'où un autre addon a ouvert son écran : c'est à lui qu'on revient. */
	private static @Nullable PaletteScreen left;

	@Override
	public void onInitializeClient() {
		PictureInPictureRendererRegistry.register(context -> new ItemRenderers.Grid());
		PictureInPictureRendererRegistry.register(context -> new ItemRenderers.FlatGrid());
		PictureInPictureRendererRegistry.register(context -> new ItemRenderers.Turning());
	}

	/** Le nouveau menu à la place de celui de SpaceCraft ; tout autre écran passe tel quel. */
	public static @Nullable Screen replace(@Nullable Screen next) {
		if (next instanceof ConstructionPaletteScreen && next != wanted) {
			return left != null && left.catalog.original == next ? left : new PaletteScreen(hand());
		}
		if (next == null) {
			left = null;
			wanted = null;
		}
		return next;
	}

	static boolean rightClick(PaletteScreen menu, Block block) {
		left = menu;
		return menu.catalog.rightClick(block);
	}

	private static InteractionHand hand() {
		var player = Minecraft.getInstance().player;
		return player != null && !(player.getMainHandItem().getItem() instanceof ConstructionToolItem)
			&& player.getOffhandItem().getItem() instanceof ConstructionToolItem ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
	}

	static void openOriginal(InteractionHand hand) {
		wanted = new ConstructionPaletteScreen(hand);
		Minecraft.getInstance().gui.setScreen(wanted);
	}
}
