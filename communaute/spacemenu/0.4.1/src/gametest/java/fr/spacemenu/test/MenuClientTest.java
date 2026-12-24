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
		if ("spaceui".equals(System.getenv("MENU_TEST"))) {
			spaceUi(context);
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

	/** Le pack SpaceUI par-dessus SpaceMenu : toutes les fenêtres, puis les menus. */
	private static void spaceUi(ClientGameTestContext context) {
		boolean photos = System.getenv("PHOTOS") != null;
		context.getInput().resizeWindow(photos ? 1920 : 1280, photos ? 1080 : 720);
		context.waitFor(mc -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null);
		CompletableFuture<?> reload = context.computeOnClient(mc -> {
			Path from = Path.of(System.getenv("SPACEUI")), to = mc.getResourcePackDirectory().resolve("SpaceUI");
			try (var files = java.nio.file.Files.walk(from)) {
				for (Path file : (Iterable<Path>) files::iterator) {
					Path copy = to.resolve(from.relativize(file).toString());
					if (java.nio.file.Files.isDirectory(file)) {
						java.nio.file.Files.createDirectories(copy);
					} else {
						java.nio.file.Files.copy(file, copy);
					}
				}
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
			var packs = mc.getResourcePackRepository();
			packs.reload();
			if (!packs.addPack("file/SpaceUI")) {
				throw new AssertionError("pack SpaceUI refusé : " + packs.getAvailableIds());
			}
			System.out.println("SPACEUI packs : " + packs.getSelectedIds() + " compatible : " + packs.getPack("file/SpaceUI").getCompatibility());
			mc.getLanguageManager().setSelected("fr_fr");
			mc.options.languageCode = "fr_fr";
			return mc.reloadResourcePacks();
		});
		context.waitFor(mc -> reload.isDone() && mc.gui.overlay() == null, 1200);
		if (!context.computeOnClient(mc -> mc.getResourcePackRepository().getSelectedIds().contains("file/SpaceUI"))) {
			throw new AssertionError("le pack SpaceUI a été retiré : une de ses images ou son shader ne se charge pas");
		}
		context.setScreen(TitleScreen::new);
		context.waitTicks(30);
		context.takeScreenshot("ui-titre");
		show(context, "ui-monde", () -> new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(new TitleScreen()));
		show(context, "ui-options", () -> new net.minecraft.client.gui.screens.options.OptionsScreen(new TitleScreen(), Minecraft.getInstance().options, false));
		show(context, "ui-packs", () -> new net.minecraft.client.gui.screens.packs.PackSelectionScreen(Minecraft.getInstance().getResourcePackRepository(), r -> { }, Minecraft.getInstance().getResourcePackDirectory(), net.minecraft.network.chat.Component.literal("Packs")));
		context.setScreen(TitleScreen::new);
		try (var world = context.worldBuilder().create()) {
			var server = world.getServer();
			if (photos) {
				photos(context, server);
				return;
			}
			for (String command : new String[] {"gamemode survival @a", "time set noon", "item replace entity @a hotbar.0 with diamond_sword", "item replace entity @a hotbar.1 with bread 12",
				"item replace entity @a hotbar.2 with cobblestone 64", "item replace entity @a weapon.offhand with shield", "item replace entity @a inventory.3 with iron_ingot 32",
				"item replace entity @a inventory.12 with oak_log 20", "xp add @a 35 points", "effect give @a speed 600", "bossbar add t \"Test\"", "bossbar set t players @a", "bossbar set t value 60",
				"recipe give @a *", "advancement grant @a only minecraft:story/root", "advancement grant @a only minecraft:story/mine_stone"}) {
				server.runCommand(command);
			}
			context.waitTicks(30);
			context.takeScreenshot("ui-jeu");
			menu(context, server, "coffre", (id, inv) -> net.minecraft.world.inventory.ChestMenu.sixRows(id, inv));
			menu(context, server, "coffre-petit", (id, inv) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inv));
			menu(context, server, "etabli", net.minecraft.world.inventory.CraftingMenu::new);
			menu(context, server, "four", net.minecraft.world.inventory.FurnaceMenu::new);
			menu(context, server, "enclume", net.minecraft.world.inventory.AnvilMenu::new);
			menu(context, server, "enchantement", net.minecraft.world.inventory.EnchantmentMenu::new);
			menu(context, server, "alambic", net.minecraft.world.inventory.BrewingStandMenu::new);
			menu(context, server, "forge", net.minecraft.world.inventory.SmithingMenu::new);
			menu(context, server, "tailleur", net.minecraft.world.inventory.StonecutterMenu::new);
			menu(context, server, "metier", net.minecraft.world.inventory.LoomMenu::new);
			menu(context, server, "meule", net.minecraft.world.inventory.GrindstoneMenu::new);
			menu(context, server, "cartographie", net.minecraft.world.inventory.CartographyTableMenu::new);
			menu(context, server, "entonnoir", net.minecraft.world.inventory.HopperMenu::new);
			menu(context, server, "distributeur", net.minecraft.world.inventory.DispenserMenu::new);
			menu(context, server, "villageois", net.minecraft.world.inventory.MerchantMenu::new);
			context.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player));
			double k = context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
			double[] middle = context.computeOnClient(mc -> new double[] {mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0});
			context.getInput().setCursorPos((middle[0] - 72) * k, (middle[1] + 66) * k);
			context.waitTicks(10);
			context.takeScreenshot("ui-inventaire");
			// Le bouton du livre de recettes.
			context.getInput().setCursorPos((middle[0] + 26) * k, (middle[1] - 13) * k);
			context.getInput().pressMouse(0);
			context.waitTicks(10);
			context.takeScreenshot("ui-recettes");
			context.getInput().setCursorPos(5, 5);
			show(context, "ui-progres", () -> new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(Minecraft.getInstance().getConnection().getAdvancements()));
			show(context, "ui-pause", () -> new net.minecraft.client.gui.screens.PauseScreen(true));
			server.runCommand("gamemode creative @a");
			context.waitTicks(10);
			show(context, "ui-creatif", () -> new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(Minecraft.getInstance().player, Minecraft.getInstance().player.connection.enabledFeatures(), false));
			context.setScreen(() -> null);
		}
	}

	private static void menu(ClientGameTestContext context, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, String name,
		java.util.function.BiFunction<Integer, net.minecraft.world.entity.player.Inventory, net.minecraft.world.inventory.AbstractContainerMenu> make) {
		server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, player) -> make.apply(id, inv),
			net.minecraft.network.chat.Component.literal(Character.toUpperCase(name.charAt(0)) + name.substring(1)))));
		context.waitTicks(8);
		context.takeScreenshot("ui-" + name);
		context.setScreen(() -> null);
		context.waitTicks(2);
	}

	/** Les photos de la page du pack : des fenêtres remplies, sans notification ni message par-dessus. */
	private static void photos(ClientGameTestContext context, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) {
		for (String command : new String[] {"gamerule show_advancement_messages false", "gamerule natural_health_regeneration false", "gamemode survival @a", "time set noon",
			"item replace entity @a hotbar.0 with diamond_sword", "item replace entity @a hotbar.1 with diamond_pickaxe", "item replace entity @a hotbar.2 with bread 12",
			"item replace entity @a hotbar.3 with torch 48", "item replace entity @a hotbar.4 with oak_planks 64", "item replace entity @a weapon.offhand with shield",
			"item replace entity @a armor.head with iron_helmet", "item replace entity @a armor.chest with iron_chestplate", "item replace entity @a armor.legs with iron_leggings",
			"item replace entity @a armor.feet with iron_boots", "item replace entity @a inventory.2 with iron_ingot 32", "item replace entity @a inventory.5 with emerald 24",
			"item replace entity @a inventory.11 with oak_log 20", "item replace entity @a inventory.15 with redstone 40", "xp set @a 24 levels", "xp set @a 45 points", "recipe give @a *",
			"advancement grant @a until minecraft:story/iron_tools",
			"summon villager ~ ~ ~3 {NoAI:1b,Silent:1b,VillagerData:{profession:\"minecraft:armorer\",level:3,type:\"minecraft:plains\"}}"}) {
			server.runCommand(command);
		}
		server.runOnServer(s -> {
			var player = s.getPlayerList().getPlayers().getFirst();
			player.setHealth(15.0F);
			player.getFoodData().setFoodLevel(15);
			player.getFoodData().setSaturation(5.0F);
		});
		// Le temps que les notifications et les messages s'en aillent.
		context.waitTicks(500);
		context.getInput().setCursorPos(5, 5);
		context.takeScreenshot("ui-jeu");
		menu(context, server, "coffre", (id, inv) -> {
			var chest = new net.minecraft.world.SimpleContainer(27);
			var items = new net.minecraft.world.item.Item[] {net.minecraft.world.item.Items.DIAMOND, net.minecraft.world.item.Items.GOLD_INGOT, net.minecraft.world.item.Items.ENDER_PEARL,
				net.minecraft.world.item.Items.COMPASS, net.minecraft.world.item.Items.GOLDEN_APPLE, net.minecraft.world.item.Items.OBSIDIAN, net.minecraft.world.item.Items.BOOK};
			for (int i = 0; i < items.length; i++) {
				chest.setItem((i * 10 + 1) % 27, new net.minecraft.world.item.ItemStack(items[i], items[i].getDefaultMaxStackSize() == 1 ? 1 : Math.min(items[i].getDefaultMaxStackSize(), 5 + i * 3)));
			}
			return net.minecraft.world.inventory.ChestMenu.threeRows(id, inv, chest);
		});
		menu(context, server, "four", (id, inv) -> {
			var oven = new net.minecraft.world.SimpleContainer(3);
			oven.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RAW_IRON, 14));
			oven.setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 8));
			oven.setItem(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 6));
			var data = new net.minecraft.world.inventory.SimpleContainerData(4);
			data.set(0, 1100);
			data.set(1, 1600);
			data.set(2, 130);
			data.set(3, 200);
			return new net.minecraft.world.inventory.FurnaceMenu(id, inv, oven, data);
		});
		server.runOnServer(s -> {
			var player = s.getPlayerList().getPlayers().getFirst();
			var villager = player.level().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, player.getBoundingBox().inflate(8)).getFirst();
			villager.setTradingPlayer(player);
			villager.openTradingScreen(player, net.minecraft.network.chat.Component.literal("Armurier"), 3);
		});
		context.waitTicks(10);
		context.takeScreenshot("ui-villageois");
		context.setScreen(() -> null);
		context.waitTicks(3);
		context.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player));
		double[] at = context.computeOnClient(mc -> new double[] {mc.getWindow().getGuiScale(), mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0});
		context.getInput().setCursorPos((at[1] - 72) * at[0], (at[2] + 66) * at[0]);
		context.waitTicks(10);
		context.takeScreenshot("ui-infobulle");
		context.getInput().setCursorPos((at[1] + 26) * at[0], (at[2] - 13) * at[0]);
		context.getInput().pressMouse(0);
		context.waitTicks(5);
		context.getInput().setCursorPos(5, 5);
		context.waitTicks(5);
		context.takeScreenshot("ui-recettes");
		show(context, "ui-progres", () -> new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(Minecraft.getInstance().getConnection().getAdvancements()));
		show(context, "ui-pause", () -> new net.minecraft.client.gui.screens.PauseScreen(true));
		server.runCommand("gamemode creative @a");
		context.waitTicks(260);
		show(context, "ui-creatif", () -> new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(Minecraft.getInstance().player, Minecraft.getInstance().player.connection.enabledFeatures(), false));
		context.setScreen(() -> null);
	}
}
