package fr.sctoolui;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/** SpaceGuide, s'il est installé : sa touche ouvre le guide du bloc montré. Sans lui, le menu n'en parle pas. */
final class GuideLink {
	private static @Nullable Method has, of;
	private static @Nullable Constructor<?> screen;
	private static @Nullable KeyMapping key;

	static {
		if (FabricLoader.getInstance().isModLoaded("spaceguide")) {
			try {
				Class<?> guides = Class.forName("fr.spaceguide.Guides"), guide = Class.forName("fr.spaceguide.Guide");
				Constructor<?> opened = Class.forName("fr.spaceguide.GuideScreen").getDeclaredConstructor(guide, Screen.class);
				opened.setAccessible(true);
				has = guides.getMethod("has", Item.class);
				of = guides.getMethod("of", Item.class);
				key = KeyMapping.get("key.spaceguide.open");
				screen = opened;
			} catch (ReflectiveOperationException changed) {
				screen = null;
			}
		}
	}

	private GuideLink() {
	}

	/** La touche du guide, ou null si ce bloc n'a pas de guide. */
	static @Nullable KeyMapping key(Item item) {
		try {
			return screen != null && key != null && Boolean.TRUE.equals(has.invoke(null, item)) ? key : null;
		} catch (ReflectiveOperationException changed) {
			return null;
		}
	}

	static @Nullable Screen open(Item item, Screen parent) {
		try {
			return (Screen) screen.newInstance(of.invoke(null, item), parent);
		} catch (ReflectiveOperationException changed) {
			return null;
		}
	}
}
