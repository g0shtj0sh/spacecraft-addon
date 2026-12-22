package fr.spacemenu.test;

import com.mojang.blaze3d.platform.NativeImage;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

/** Recharge les ressources pour afficher l'écran Mojang, et vérifie sa couleur sur une capture. */
public final class MenuClientTest implements FabricClientGameTest {
	/** Une photo de chaque menu, hors du monde puis en jeu, pour vérifier le thème partout. */
	private static void menus(ClientGameTestContext context) {
		context.getInput().resizeWindow(1920, 1080);
		context.waitFor(mc -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null);
		context.runOnClient(mc -> {
			mc.options.guiScale().set(2);
			mc.resizeGui();
		});
		context.waitTicks(30);
		context.takeScreenshot("20-titre");
		show(context, "21-choix-du-monde", () -> new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(new TitleScreen()));
		show(context, "22-multijoueur", () -> new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(new TitleScreen()));
		show(context, "23-options", () -> new net.minecraft.client.gui.screens.options.OptionsScreen(new TitleScreen(), Minecraft.getInstance().options, false));
		hoverFirstButton(context, "24-options-survol");
		show(context, "25-langue", () -> new net.minecraft.client.gui.screens.options.LanguageSelectScreen(new TitleScreen(), Minecraft.getInstance().options, Minecraft.getInstance().getLanguageManager()));
		show(context, "26-accessibilite", () -> new net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen(new TitleScreen(), Minecraft.getInstance().options));
		show(context, "27-graphismes", () -> new net.minecraft.client.gui.screens.options.VideoSettingsScreen(new TitleScreen(), Minecraft.getInstance(), Minecraft.getInstance().options));
		context.runOnClient(mc -> net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, () -> mc.setScreenAndShow(new TitleScreen())));
		context.waitTicks(40);
		context.takeScreenshot("28-creer-un-monde");
		context.setScreen(TitleScreen::new);
		context.waitTicks(10);
		try (var world = context.worldBuilder().create()) {
			context.waitTicks(60);
			show(context, "30-pause", () -> new net.minecraft.client.gui.screens.PauseScreen(true));
			show(context, "31-options-en-jeu", () -> new net.minecraft.client.gui.screens.options.OptionsScreen(new net.minecraft.client.gui.screens.PauseScreen(true), Minecraft.getInstance().options, true));
			show(context, "32-graphismes-en-jeu", () -> new net.minecraft.client.gui.screens.options.VideoSettingsScreen(new net.minecraft.client.gui.screens.PauseScreen(true), Minecraft.getInstance(), Minecraft.getInstance().options));
			context.setScreen(() -> null);
		}
	}

	private static void show(ClientGameTestContext context, String name, java.util.function.Supplier<net.minecraft.client.gui.screens.Screen> screen) {
		context.getInput().setCursorPos(5, 5);
		context.setScreen(screen);
		context.waitTicks(30);
		context.takeScreenshot(name);
	}

	private static void hoverFirstButton(ClientGameTestContext context, String name) {
		double[] at = context.computeOnClient(mc -> {
			for (var child : mc.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.Button b && b.getWidth() > 100) {
					double k = mc.getWindow().getGuiScale();
					return new double[] {(b.getX() + b.getWidth() / 2.0) * k, (b.getY() + b.getHeight() / 2.0) * k};
				}
			}
			return new double[] {5, 5};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(10);
		context.takeScreenshot(name);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if ("film".equals(System.getenv("MENU_TEST"))) {
			film(context);
			return;
		}
		if ("menus".equals(System.getenv("MENU_TEST"))) {
			menus(context);
			return;
		}
		context.getInput().resizeWindow(1280, 720);
		context.waitFor(mc -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null);
		context.waitTicks(40);
		context.takeScreenshot("10-titre");
		double scale = context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		context.getInput().setCursorPos((22 + 40) * scale, 90 * scale);
		context.waitTicks(20);
		context.takeScreenshot("11-titre-survol");
		context.getInput().resizeWindow(1920, 1080);
		context.waitTicks(20);
		context.takeScreenshot("12-titre-grand");
		// Comme chez le joueur : grand écran, échelle d'interface 2.
		context.runOnClient(mc -> {
			mc.options.guiScale().set(2);
			mc.resizeGui();
		});
		context.waitTicks(20);
		context.takeScreenshot("14-titre-echelle-2");
		// Un vrai clic sur « Options » doit ouvrir les options : la souris tombe juste malgré l'agrandissement.
		double[] options = context.computeOnClient(mc -> {
			for (var child : mc.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().startsWith("Options")) {
					float k = fr.spacemenu.TitleScaling.factor();
					double gs = mc.getWindow().getGuiScale();
					return new double[]{(b.getX() + b.getWidth() / 2.0) * k * gs, (b.getY() + b.getHeight() / 2.0) * k * gs};
				}
			}
			throw new AssertionError("bouton Options introuvable");
		});
		context.getInput().setCursorPos(options[0], options[1]);
		context.waitTicks(3);
		context.takeScreenshot("15-survol-options");
		context.getInput().pressMouse(0);
		context.waitTicks(5);
		if (!context.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.options.OptionsScreen)) {
			throw new AssertionError("le clic sur Options n'ouvre pas les options");
		}
		context.setScreen(TitleScreen::new);
		context.runOnClient(mc -> {
			mc.options.guiScale().set(0);
			mc.resizeGui();
		});
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(20);
		context.takeScreenshot("13-titre-petit");
		context.getInput().resizeWindow(1024, 768);
		context.waitTicks(5);
		CompletableFuture<?> reload = context.computeOnClient(Minecraft::reloadResourcePacks);
		context.waitTicks(14);
		Path shot = context.takeScreenshot("01-ecran-mojang");
		context.waitFor(mc -> reload.isDone() && mc.gui.overlay() == null);
		context.takeScreenshot("02-menu-principal");
		int corner = pixel(shot, 8, 8);
		if ((corner & 0xFFFFFF) != 0x0B0F1E) {
			throw new AssertionError("fond de l'écran Mojang : " + Integer.toHexString(corner & 0xFFFFFF) + " au lieu de 0b0f1e");
		}
	}

	private static int pixel(Path file, int x, int y) {
		try (NativeImage image = NativeImage.read(java.nio.file.Files.newInputStream(file))) {
			return image.getPixel(x, y);
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
	}

	/** Captures pour la page du mod, puis un film image par image du menu en français. */
	private static void film(ClientGameTestContext context) {
		context.getInput().resizeWindow(1920, 1080);
		context.waitFor(mc -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null);
		context.runOnClient(mc -> {
			mc.getLanguageManager().setSelected("fr_fr");
			mc.options.languageCode = "fr_fr";
		});
		// L'écran Mojang apparaît pendant le rechargement de la langue.
		CompletableFuture<?> reload = context.computeOnClient(Minecraft::reloadResourcePacks);
		context.waitTicks(16);
		context.takeScreenshot("photo-mojang");
		context.waitFor(mc -> reload.isDone() && mc.gui.overlay() == null);
		context.setScreen(TitleScreen::new);
		context.runOnClient(mc -> fr.spacemenu.space.SpaceScene.filmTime = 9.0F);
		context.getInput().setCursorPos(1300, 520);
		context.waitTicks(10);
		context.takeScreenshot("photo-menu");

		// Le film : 12 secondes à 30 images par seconde, en 1280×720.
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(10);
		double scale = context.computeOnClient(mc -> mc.getWindow().getGuiScale() * fr.spacemenu.TitleScaling.factor());
		int frames = 360;
		for (int i = 0; i < frames; i++) {
			float t = 4.0F + i / 30.0F;
			context.runOnClient(mc -> fr.spacemenu.space.SpaceScene.filmTime = t);
			double x;
			double y;
			if (i < 270) {
				// La souris se promène lentement à droite : le décor suit.
				double a = i / 270.0 * Math.PI * 2.0;
				x = 900 + Math.cos(a) * 260;
				y = 380 + Math.sin(a * 2.0) * 140;
			} else {
				// Puis elle vient survoler les boutons.
				double u = Math.min(1.0, (i - 270) / 45.0);
				int target = i < 315 ? 0 : 1;
				double tx = (22 + 60) * scale;
				double ty = (target == 0 ? 75 : 99) * scale;
				x = 900 + (tx - 900) * u;
				y = 380 + (ty - 380) * u;
				if (i >= 315) {
					x = tx;
					y = 75 * scale + (99 - 75) * scale * Math.min(1.0, (i - 315) / 20.0);
				}
			}
			context.getInput().setCursorPos(x, y);
			context.waitTick();
			context.takeScreenshot(String.format("film-%03d", i));
		}
		context.runOnClient(mc -> fr.spacemenu.space.SpaceScene.filmTime = Float.NaN);
	}
}
