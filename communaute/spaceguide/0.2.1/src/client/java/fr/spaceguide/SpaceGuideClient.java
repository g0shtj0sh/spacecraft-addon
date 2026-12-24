package fr.spaceguide;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

public final class SpaceGuideClient implements ClientModInitializer {
	private static KeyMapping key;

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("spaceguide", path);
	}

	static Component keyName() {
		return key.getTranslatedKeyMessage();
	}

	/** « H : voir comment ça marche ». */
	public static Component hint() {
		return Component.translatable("gui.spaceguide.tooltip", keyName().copy().withColor(0xFFB000)).withColor(0x8D97A1);
	}

	@Override
	public void onInitializeClient() {
		key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.spaceguide.open", InputConstants.Type.KEYSYM, InputConstants.KEY_H,
			KeyMapping.Category.register(id("main"))));
		PictureInPictureRendererRegistry.register(context -> new GuideRenderer());
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (Guides.has(stack.getItem())) {
				lines.add(hint());
			}
		});
		// Dans un inventaire ou la palette de l'outil : la touche ouvre le guide du bloc survolé.
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenKeyboardEvents.allowKeyPress(screen).register((current, event) -> {
			if (!key.matches(event) || current.getFocused() instanceof EditBox box && box.isFocused()) {
				return true;
			}
			Item item = hovered(current);
			if (item == null || !Guides.has(item)) {
				return true;
			}
			client.gui.setScreen(new GuideScreen(Guides.of(item), current));
			return false;
		}));
		// En jeu, sans rien survoler : la liste de tous les guides.
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (key.consumeClick()) {
				if (client.gui.screen() == null && client.player != null) {
					client.gui.setScreen(new GuideListScreen(null));
				}
			}
		});
	}

	private static @Nullable Item hovered(Screen screen) {
		if (screen instanceof AbstractContainerScreen<?>) {
			Slot slot = (Slot) read(AbstractContainerScreen.class, screen, "hoveredSlot");
			return slot == null || !slot.hasItem() ? null : slot.getItem().getItem();
		}
		if (screen.getClass().getName().equals("com.spacecraft.client.construction.ConstructionPaletteScreen")) {
			Object cell = read(screen.getClass(), screen, "hoveredCell");
			if (cell != null) {
				try {
					Method block = cell.getClass().getDeclaredMethod("block");
					block.setAccessible(true);
					return ((Block) block.invoke(cell)).asItem();
				} catch (ReflectiveOperationException changed) {
					return null;
				}
			}
		}
		return null;
	}

	private static @Nullable Object read(Class<?> owner, Object from, String name) {
		try {
			Field field = owner.getDeclaredField(name);
			field.setAccessible(true);
			return field.get(from);
		} catch (ReflectiveOperationException changed) {
			return null;
		}
	}
}
