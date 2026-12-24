package fr.sctoolui;

import com.spacecraft.client.construction.ConstructionPaletteScreen;
import com.spacecraft.client.input.ModKeyMappings;
import com.spacecraft.content.item.ConstructionShortcuts;
import com.spacecraft.content.item.ConstructionToolItem;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.sctoolui.test.FakeAddon;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import org.lwjgl.glfw.GLFW;

/** Le nouveau menu, essayé avec de vraies touches et de vrais clics. */
public final class PaletteTest implements FabricClientGameTest {
	private final List<String> bad = new ArrayList<>();
	private ClientGameTestContext context;
	private TestSingleplayerContext world;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.getInput().resizeWindow(1600, 900);
		context.runOnClient(mc -> {
			mc.getLanguageManager().setSelected("fr_fr");
			mc.options.languageCode = "fr_fr";
			mc.options.guiScale().set(3);
			mc.reloadResourcePacks();
		});
		context.waitTicks(20);
		context.waitFor(mc -> mc.gui.overlay() == null, 1200);
		try (TestSingleplayerContext made = context.worldBuilder().create()) {
			world = made;
			run("time set noon");
			run("gamemode creative @a");
			run("item replace entity @a hotbar.0 with spacecraft:construction_tool");
			context.waitTicks(30);
			step("contenu", this::content);
			step("gestes", this::gestures);
			if (System.getenv("PALETTE_SEUL") != null) {
				step("survie", this::survival);
				step("faux addon", this::fakeAddon);
				check(context.computeOnClient(mc -> GuideLink.key(block("spacecraft:refinery").asItem()) == null), "un guide sans SpaceGuide");
				System.out.println("PALETTE fin sans les autres mods : " + (bad.isEmpty() ? "bon" : bad));
				return;
			}
			step("guide", this::guide);
			step("trappes", this::traps);
			step("survie", this::survival);
			step("tailles", this::sizes);
			step("faux addon", this::fakeAddon);
			step("coût", this::cost);
		}
		System.out.println(bad.isEmpty() ? "PALETTE tout est bon" : "PALETTE RATÉ " + String.join(" | ", bad));
		if (!bad.isEmpty()) {
			throw new AssertionError(String.join(" | ", bad));
		}
	}

	private void step(String name, Runnable what) {
		int before = bad.size();
		try {
			what.run();
		} catch (RuntimeException | AssertionError failure) {
			failure.printStackTrace();
			bad.add(name + " : " + failure);
		}
		System.out.println("PALETTE " + name + (bad.size() == before ? " ok" : " RATÉ " + bad.subList(before, bad.size())));
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitTicks(2);
	}

	private void check(boolean good, String what) {
		if (!good) {
			bad.add(what);
		}
	}

	private void run(String command) {
		world.getServer().runCommand(command);
	}

	private static Block block(String id) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
	}

	private void open() {
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitTicks(2);
		context.getInput().pressKey(ModKeyMappings.CONSTRUCTION_PALETTE);
		context.waitTicks(3);
		check(is(PaletteScreen.class), "G n'ouvre pas le nouveau menu : " + context.computeOnClient(mc -> String.valueOf(mc.gui.screen())));
	}

	private boolean is(Class<?> type) {
		return context.computeOnClient(mc -> type.isInstance(mc.gui.screen()));
	}

	private static PaletteScreen menu(Minecraft mc) {
		return (PaletteScreen) mc.gui.screen();
	}

	private void point(double[] at) {
		int scale = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
		context.getInput().setCursorPos(at[0] * scale, at[1] * scale);
		context.waitTicks(1);
	}

	/** Va à la catégorie du bloc, le fait défiler à l'écran et le survole. */
	private void hover(Block block) {
		int family = context.computeOnClient(mc -> menu(mc).catalog.familyOf(block));
		check(family >= 0, "bloc absent du menu : " + block);
		if (context.computeOnClient(mc -> menu(mc).family) != family) {
			point(context.computeOnClient(mc -> menu(mc).familyCenter(family)));
			context.getInput().pressMouse(0);
			context.waitTicks(1);
			check(context.computeOnClient(mc -> menu(mc).family) == family, "le bouton de la catégorie " + family + " ne l'ouvre pas");
		}
		for (int i = 0; i < 40 && context.computeOnClient(mc -> menu(mc).cellCenter(block)) == null; i++) {
			point(context.computeOnClient(mc -> menu(mc).cellCenter(menu(mc).catalog.families.get(family).blocks().get(firstVisible(menu(mc))))));
			context.getInput().scroll(-1);
			context.waitTicks(1);
		}
		double[] at = context.computeOnClient(mc -> menu(mc).cellCenter(block));
		check(at != null, "impossible de faire défiler jusqu'à " + block);
		if (at != null) {
			point(at);
			check(context.computeOnClient(mc -> menu(mc).shown) == block, "la fiche ne montre pas " + block);
		}
	}

	private static int firstVisible(PaletteScreen menu) {
		List<Block> blocks = menu.catalog.families.get(menu.family).blocks();
		for (int i = 0; i < blocks.size(); i++) {
			if (menu.cellCenter(blocks.get(i)) != null) {
				return i;
			}
		}
		return 0;
	}

	private Block selected() {
		return context.computeOnClient(mc -> ConstructionToolItem.selectedBlock(mc.player.getMainHandItem()));
	}

	private Block shortcut(int slot) {
		return context.computeOnClient(mc -> {
			var stack = mc.player.getInventory().getItem(slot);
			return ConstructionShortcuts.isShortcut(stack) ? ConstructionToolItem.selectedBlock(stack) : null;
		});
	}

	// ---------------------------------------------------------------- les essais

	/** Tous les blocs du menu d'origine sont là, une seule fois, et chaque catégorie s'ouvre. */
	private void content() {
		open();
		context.waitTicks(5);
		context.takeScreenshot("p-ouverture");
		context.runOnClient(mc -> {
			ConstructionPaletteScreen original = new ConstructionPaletteScreen(InteractionHand.MAIN_HAND);
			original.init(100_000, 100_000);
			List<Block> ours = menu(mc).catalog.families.stream().flatMap(family -> family.blocks().stream()).toList();
			Set<Block> once = new HashSet<>(ours);
			check(once.size() == ours.size(), "des blocs en double");
			int theirs = 0, cut = 0;
			for (ConstructionDefinitions.Entry entry : ConstructionDefinitions.declared()) {
				if (entry.isLeader() && original.cellCenter(entry.block()) != null) {
					theirs++;
					check(once.contains(entry.block()), "manque " + entry.block());
				}
			}
			check(theirs == ours.size(), "menu d'origine " + theirs + ", nouveau " + ours.size());
			StringBuilder names = new StringBuilder();
			menu(mc).catalog.families.forEach(family -> names.append(family.name().getString()).append(' ').append(family.blocks().size()).append(", "));
			System.out.println("PALETTE blocs " + ours.size() + " : " + names);
		});
		int families = context.computeOnClient(mc -> menu(mc).catalog.families.size());
		for (int i = 0; i < families; i++) {
			int index = i;
			Block last = context.computeOnClient(mc -> menu(mc).catalog.families.get(index).blocks().getLast());
			hover(last);
			context.waitTicks(4);
			context.takeScreenshot("p-cat-" + i);
		}
		// Un texte trop long pour deux lignes serait coupé.
		context.runOnClient(mc -> {
			for (var family : menu(mc).catalog.families) {
				for (Block block : family.blocks()) {
					int lines = menu(mc).aboutLines(block);
					if (lines > 2) {
						System.out.println("PALETTE description sur " + lines + " lignes : " + block.getName().getString());
					}
				}
			}
		});
	}

	private void gestures() {
		Block battery = block("spacecraft:battery"), refinery = block("spacecraft:refinery");
		open();
		hover(battery);
		context.getInput().pressMouse(0);
		context.waitTicks(5);
		check(context.computeOnClient(mc -> mc.gui.screen() == null), "un clic sur un bloc ne ferme pas le menu");
		check(selected() == battery, "bloc choisi : " + selected());
		open();
		check(context.computeOnClient(mc -> menu(mc).shown) == battery, "le menu ne se rouvre pas sur le bloc choisi");
		hover(refinery);
		context.getInput().pressKey(options -> options.keyHotbarSlots[3]);
		context.waitTicks(6);
		check(shortcut(3) == refinery, "la touche 4 ne met pas le bloc dans la barre : " + shortcut(3));
		drag(context.computeOnClient(mc -> menu(mc).cellCenter(refinery)), slot(5), "p-glisser");
		check(shortcut(5) == refinery, "glisser un bloc sur la barre ne marche pas : " + shortcut(5));
		drag(slot(5), slot(6), null);
		check(shortcut(6) == refinery && shortcut(5) == null, "déplacer un raccourci ne marche pas");
		drag(slot(6), new double[] {30, 30}, null);
		check(shortcut(6) == null, "glisser un raccourci dehors ne l'enlève pas");
		point(slot(3));
		context.getInput().pressMouse(1);
		context.waitTicks(6);
		check(shortcut(3) == null, "le clic droit n'enlève pas le raccourci");
		// Une armure déplie ses formes sans fermer le menu, puis une forme se prend.
		Block armor = context.computeOnClient(mc -> menu(mc).catalog.families.stream().flatMap(family -> family.blocks().stream())
			.filter(candidate -> !ConstructionDefinitions.variants(candidate).isEmpty()).findFirst().orElseThrow());
		hover(armor);
		context.getInput().pressMouse(0);
		context.waitTicks(6);
		check(is(PaletteScreen.class) && selected() == armor, "l'armure ne se déplie pas");
		context.takeScreenshot("p-formes");
		Block form = context.computeOnClient(mc -> ConstructionDefinitions.variants(armor).getLast().block());
		for (int i = 0; i < 12 && context.computeOnClient(mc -> menu(mc).cellCenter(form)) == null; i++) {
			context.getInput().scroll(-1);
			context.waitTicks(1);
		}
		point(context.computeOnClient(mc -> menu(mc).cellCenter(form)));
		context.getInput().pressMouse(0);
		context.waitTicks(6);
		check(selected() == form && context.computeOnClient(mc -> mc.gui.screen() == null), "la forme n'est pas prise : " + selected());
		open();
		check(context.computeOnClient(mc -> menu(mc).cellCenter(form) != null && menu(mc).shown == form), "le menu ne se rouvre pas sur la forme choisie");
		context.takeScreenshot("p-forme-choisie");
		context.getInput().pressKey(ModKeyMappings.CONSTRUCTION_PALETTE);
		context.waitTicks(2);
		check(context.computeOnClient(mc -> mc.gui.screen() == null), "G ne referme pas le menu");
		open();
		context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		context.waitTicks(2);
		check(context.computeOnClient(mc -> mc.gui.screen() == null), "Échap ne ferme pas le menu");
		// L'outil en main, clic droit avec la visée accroupie : même menu. Puis le bouton du menu d'origine.
		context.runOnClient(mc -> ConstructionToolItem.openPalette.accept(InteractionHand.MAIN_HAND));
		context.waitTicks(2);
		check(is(PaletteScreen.class), "l'outil lui-même ouvre l'ancien menu");
		point(context.computeOnClient(mc -> menu(mc).originalCenter()));
		context.waitTicks(2);
		context.getInput().pressMouse(0);
		context.waitTicks(3);
		check(is(ConstructionPaletteScreen.class), "le bouton n'ouvre pas le menu d'origine");
		context.takeScreenshot("p-origine");
	}

	private double[] slot(int slot) {
		return context.computeOnClient(mc -> menu(mc).slotCenter(slot));
	}

	private void drag(double[] from, double[] to, String picture) {
		point(from);
		context.getInput().holdMouse(0);
		context.waitTicks(1);
		point(new double[] {(from[0] + to[0]) / 2, (from[1] + to[1]) / 2});
		point(to);
		if (picture != null) {
			context.takeScreenshot(picture);
		}
		context.getInput().releaseMouse(0);
		context.waitTicks(6);
	}

	private void guide() {
		open();
		hover(block("spacecraft:refinery"));
		context.getInput().pressKey(GLFW.GLFW_KEY_H);
		context.waitTicks(10);
		String name = context.computeOnClient(mc -> String.valueOf(mc.gui.screen() == null ? null : mc.gui.screen().getClass().getName()));
		check(name.equals("fr.spaceguide.GuideScreen"), "H n'ouvre pas le guide : " + name);
		check(context.computeOnClient(mc -> mc.gui.screen().getTitle().getString()).equals(block("spacecraft:refinery").getName().getString()), "ce n'est pas le guide du bon bloc");
		context.takeScreenshot("p-guide");
		context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		context.waitTicks(3);
		check(is(PaletteScreen.class), "fermer le guide ne revient pas au menu");
	}

	private void traps() {
		open();
		Block trap = context.computeOnClient(mc -> menu(mc).catalog.families.stream().flatMap(family -> family.blocks().stream())
			.filter(candidate -> "2x2".equals(DecoLink.size(candidate))).findFirst().orElse(null));
		check(trap != null, "pas de trappe 2x2 dans le menu");
		if (trap == null) {
			return;
		}
		hover(trap);
		context.waitTicks(3);
		context.takeScreenshot("p-trappe");
		context.getInput().pressMouse(1);
		context.waitTicks(4);
		String name = context.computeOnClient(mc -> String.valueOf(mc.gui.screen() == null ? null : mc.gui.screen().getClass().getName()));
		check(name.equals("fr.spacedeco.client.trap.StyleScreen"), "le clic droit n'ouvre pas les styles : " + name);
		context.takeScreenshot("p-styles");
		context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		context.waitTicks(3);
		check(is(PaletteScreen.class), "fermer les styles ne revient pas au nouveau menu");
		check(context.computeOnClient(mc -> menu(mc).family == menu(mc).catalog.familyOf(trap)), "fermer les styles change de catégorie");
	}

	/** En survie : une pièce en quantité suffisante, une autre à moitié, le reste absent. */
	private void survival() {
		run("clear @a");
		run("item replace entity @a hotbar.0 with spacecraft:construction_tool");
		run("gamemode survival @a");
		Block refinery = block("spacecraft:refinery");
		ConstructionDefinition definition = ConstructionDefinitions.get(refinery);
		List<net.minecraft.world.item.Item> items = new ArrayList<>();
		for (int i = 0; i < definition.unitCount(); i++) {
			if (!items.contains(definition.unit(i))) {
				items.add(definition.unit(i));
			}
		}
		run("give @a " + BuiltInRegistries.ITEM.getKey(items.get(0)) + " " + definition.totalOf(items.get(0)));
		run("give @a " + BuiltInRegistries.ITEM.getKey(items.get(1)) + " " + Math.max(1, definition.totalOf(items.get(1)) / 2));
		context.waitTicks(10);
		open();
		hover(refinery);
		context.waitTicks(3);
		context.takeScreenshot("p-survie");
		boolean[] missing = context.computeOnClient(mc -> menu(mc).missing());
		check(missing.length == items.size() && !missing[0], "la pièce complète est comptée manquante");
		for (int i = 1; i < missing.length; i++) {
			check(missing[i], "pièce manquante pas signalée : " + items.get(i));
		}
		// Celui qui a le plus de pièces différentes : tout doit tenir dans la fiche.
		Block most = context.computeOnClient(mc -> {
			Block best = refinery;
			int parts = 0;
			for (var family : menu(mc).catalog.families) {
				for (Block candidate : family.blocks()) {
					int count = (int) menu(mc).catalog.definition(candidate).groups().stream().map(ConstructionDefinition.ComponentGroup::item).distinct().count();
					if (count > parts) {
						parts = count;
						best = candidate;
					}
				}
			}
			System.out.println("PALETTE le plus de pièces : " + parts + ", " + best);
			return best;
		});
		hover(most);
		context.waitTicks(3);
		context.takeScreenshot("p-survie-max");
		run("gamemode creative @a");
		run("clear @a");
		run("item replace entity @a hotbar.0 with spacecraft:construction_tool");
		context.waitTicks(10);
	}

	private void sizes() {
		int[][] windows = {{1920, 1080, 4}, {1920, 1080, 2}, {1280, 720, 3}, {1280, 720, 2}, {960, 720, 3}, {854, 480, 2}};
		run("gamemode survival @a");
		context.waitTicks(5);
		for (int[] window : windows) {
			context.getInput().resizeWindow(window[0], window[1]);
			context.runOnClient(mc -> mc.options.guiScale().set(window[2]));
			context.waitTicks(3);
			open();
			hover(block("spacecraft:refinery"));
			context.waitTicks(3);
			String name = window[0] + "x" + window[1] + "-" + window[2];
			context.takeScreenshot("p-taille-" + name);
			String out = context.computeOnClient(mc -> menu(mc).outside());
			check(out == null, name + " : " + out);
			check(context.computeOnClient(mc -> menu(mc).allFamiliesShown()), name + " : des catégories sont cachées");
			hover(block("spaceshield:shield_generator"));
			context.waitTicks(3);
			context.takeScreenshot("p-max-" + name);
		}
		run("gamemode creative @a");
		context.getInput().resizeWindow(1600, 900);
		context.runOnClient(mc -> mc.options.guiScale().set(3));
		context.waitTicks(3);
	}

	private void fakeAddon() {
		FakeAddon.on = true;
		try {
			open();
			Block last = context.computeOnClient(mc -> menu(mc).catalog.families.stream().filter(family -> family.blocks().size() > 60).findFirst().orElseThrow().blocks().getLast());
			hover(last);
			context.waitTicks(3);
			context.takeScreenshot("p-faux-addon");
			context.getInput().pressMouse(1);
			context.waitTicks(1);
			check(is(PaletteScreen.class), "un clic droit sur un bloc ordinaire change d'écran");
		} finally {
			FakeAddon.on = false;
		}
	}

	/** Ce que coûte l'ouverture, et combien de fois la grille est redessinée quand rien ne bouge. */
	private void cost() {
		context.runOnClient(mc -> {
			for (int i = 0; i < 30; i++) {
				new PaletteScreen(InteractionHand.MAIN_HAND);
			}
			long before = System.nanoTime();
			for (int i = 0; i < 30; i++) {
				new PaletteScreen(InteractionHand.MAIN_HAND);
			}
			System.out.printf("PALETTE ouverture %.2f ms%n", (System.nanoTime() - before) / 30e6);
		});
		open();
		context.waitTicks(5);
		int before = context.computeOnClient(mc -> ItemRenderers.drawn);
		context.waitTicks(20);
		int drawn = context.computeOnClient(mc -> ItemRenderers.drawn) - before;
		System.out.println("PALETTE grille redessinée " + drawn + " fois en une seconde sans bouger");
		check(drawn == 0, "la grille se redessine sans raison : " + drawn);
	}
}
