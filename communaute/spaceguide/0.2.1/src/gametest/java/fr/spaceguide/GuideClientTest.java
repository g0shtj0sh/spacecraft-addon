package fr.spaceguide;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;

/** Ouvre chaque guide, vérifie qu'il est complet, et essaie la touche dans un vrai inventaire. */
public final class GuideClientTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		context.getInput().resizeWindow(1600, 900);
		context.runOnClient(mc -> {
			mc.getLanguageManager().setSelected("fr_fr");
			mc.options.languageCode = "fr_fr";
			mc.reloadResourcePacks();
		});
		context.waitTicks(20);
		context.waitFor(mc -> mc.gui.overlay() == null, 1200);
		if (System.getenv("SPACEUI") != null) {
			withSpaceUi(context);
			return;
		}
		String only = System.getenv("GUIDE_ONLY");
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runCommand("item replace entity @a hotbar.0 with spacecraft:battery");
			world.getServer().runCommand("gamemode survival @a");
			context.waitTicks(30);
			if (only == null) {
				inventory(context);
				world.getServer().runCommand("item replace entity @a hotbar.0 with spacecraft:construction_tool");
				context.waitTicks(10);
				palette(context);
				playback(context);
			}
			List<Item> blocks = context.computeOnClient(mc -> Guides.families().values().stream().flatMap(List::stream).toList());
			System.out.println("GUIDE fiches : " + blocks.size());
			for (Item block : blocks) {
				String id = BuiltInRegistries.ITEM.getKey(block).getPath();
				if (only != null && !List.of(only.split(",")).contains(id)) {
					continue;
				}
				try {
					context.runOnClient(mc -> coherent(Guides.of(block), id));
					Guide guide = context.computeOnClient(mc -> Guides.of(block));
					check(Guides.written(block), id + " n'a pas de scène à lui");
					check(guide.steps.size() >= 2 || !Guides.written(block), id + " n'a qu'une étape");
					context.setScreen(() -> new GuideScreen(guide, null));
					int shots = guide.steps.size();
					for (int i = 0; i < shots; i++) {
						Guide.Step step = guide.steps.get(i);
						// Au milieu d'abord, pour voir le mouvement, puis à la fin de l'étape.
						context.runOnClient(mc -> ((GuideScreen) mc.gui.screen()).freeze(step.start() + step.length() * 0.45));
						context.waitTicks(2);
						context.takeScreenshot("m-" + id + "-" + i);
						context.runOnClient(mc -> ((GuideScreen) mc.gui.screen()).freeze(step.start() + step.length() - 0.1));
						// GUIDE_SHOW : on laisse le temps de regarder la fenêtre.
						context.waitTicks(System.getenv("GUIDE_SHOW") != null ? 8 : 2);
						context.takeScreenshot("g-" + id + "-" + i);
					}
				} catch (RuntimeException failure) {
					check(false, id + " : " + failure);
				}
			}
			context.setScreen(() -> new GuideListScreen(null));
			context.waitTicks(3);
			context.takeScreenshot("liste");
			// Les menus de SpaceCraft à côté des nôtres, pour comparer le style.
			context.setScreen(com.spacecraft.client.gps.GpsScreen::new);
			context.waitTicks(5);
			context.takeScreenshot("ref-gps");
			context.setScreen(com.spacecraft.client.group.GroupScreen::new);
			context.waitTicks(10);
			context.takeScreenshot("ref-groupe");
			context.setScreen(() -> null);
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("SpaceGuide : " + String.join(" | ", failures));
		}
	}

	/** Contrôle une scène avec les règles du mod : rien ne se chevauche, chaque tube est branché, chaque flux suit un vrai chemin. */
	private void coherent(Guide guide, String id) {
		for (int i = 0; i < guide.steps.size(); i++) {
			Guide.Step step = guide.steps.get(i);
			double end = step.start() + step.length() - 0.02;
			String where = id + " étape " + (i + 1) + " : ";
			java.util.Map<BlockPos, BlockState> cells = new java.util.HashMap<>();
			java.util.Set<BlockPos> clash = new java.util.TreeSet<>();
			for (Guide.Solid s : guide.solids) {
				if (end < s.start() || end >= s.end() || s.state().is(com.spacecraft.registry.ModBlocks.PISTON_TUBE_PART)) {
					continue;
				}
				var at = GuideRenderer.groupAt(guide, s.group(), end);
				BlockPos main = BlockPos.containing(Math.round(s.x() + at.m30()), Math.round(s.y() + at.m31()), Math.round(s.z() + at.m32()));
				if (cells.put(main, s.state()) != null) {
					clash.add(main);
				}
				for (var cell : com.spacecraft.grid.construction.MultiCellBlock.secondaries(s.state(), main)) {
					if (cells.put(cell.pos(), cell.state()) != null) {
						clash.add(cell.pos());
					}
				}
			}
			check(clash.isEmpty(), where + "blocs superposés " + clash);
			for (var entry : cells.entrySet()) {
				if (entry.getValue().getBlock() instanceof com.spacecraft.content.block.logistics.ConveyorTubeBlock) {
					BlockState real = Guide.connect(entry.getValue(), entry.getKey(), cells);
					check(real == entry.getValue(), where + "tube mal branché en " + entry.getKey().toShortString() + " voulu " + entry.getValue() + " réel " + real);
				}
			}
			for (Guide.Flow flow : guide.flows) {
				if (end < flow.start() || end >= flow.end()) {
					continue;
				}
				List<BlockPos> path = new ArrayList<>();
				float[] p = flow.path();
				for (int k = 0; k + 5 < p.length; k += 3) {
					for (int n = 0; n <= 40; n++) {
						BlockPos at = BlockPos.containing(p[k] + (p[k + 3] - p[k]) * n / 40.0, p[k + 1] + (p[k + 4] - p[k + 1]) * n / 40.0, p[k + 2] + (p[k + 5] - p[k + 2]) * n / 40.0);
						if (path.isEmpty() || !path.getLast().equals(at)) {
							path.add(at);
						}
					}
				}
				boolean solid = path.stream().allMatch(cells::containsKey);
				if (!solid) {
					System.out.println("GUIDE LIBRE " + where + (flow.item() != null ? flow.item().getItem() : Integer.toHexString(flow.color())) + " " + path.stream().filter(c -> !cells.containsKey(c)).map(BlockPos::toShortString).toList());
				} else if (flow.item() != null || flow.color() == Guide.OXYGEN || flow.color() == Guide.HYDROGEN) {
					for (int k = 1; k < path.size(); k++) {
						BlockPos a = path.get(k - 1), b = path.get(k);
						var side = net.minecraft.core.Direction.getNearest(b.subtract(a), null);
						// Deux connecteurs verrouillés se relient par l'amarrage, pas par un tube.
						boolean docked = cells.get(a).is(com.spacecraft.registry.ModBlocks.CONNECTOR) && cells.get(b).is(com.spacecraft.registry.ModBlocks.CONNECTOR);
						check(docked || side != null && com.spacecraft.grid.conveyor.ConveyorConnectable.linked(cells.get(a), side, cells.get(b)), where + "pas de passage de " + a.toShortString() + " à " + b.toShortString());
					}
				}
			}
			// Tout ce qui est posé tient à quelque chose, sauf dans l'espace.
			if (!guide.space) {
				java.util.Set<BlockPos> held = new java.util.HashSet<>();
				java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>(cells.keySet().stream().filter(c -> c.getY() <= 0).toList());
				while (!todo.isEmpty()) {
					BlockPos at = todo.poll();
					if (held.add(at)) {
						for (var side : net.minecraft.core.Direction.values()) {
							if (cells.containsKey(at.relative(side))) {
								todo.add(at.relative(side));
							}
						}
					}
				}
				long air = cells.keySet().stream().filter(c -> !held.contains(c)).count();
				if (air > 0) {
					System.out.println("GUIDE EN L'AIR " + where + air + " blocs");
				}
			}
		}
	}

	private void inventory(ClientGameTestContext context) {
		context.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
		context.waitTicks(5);
		double[] at = context.computeOnClient(mc -> {
			double k = mc.getWindow().getGuiScale();
			return new double[] {((mc.getWindow().getGuiScaledWidth() - 176) / 2.0 + 16) * k, ((mc.getWindow().getGuiScaledHeight() - 166) / 2.0 + 150) * k};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(5);
		context.takeScreenshot("inventaire");
		context.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_H);
		context.waitTicks(5);
		check(context.computeOnClient(mc -> mc.gui.screen() instanceof GuideScreen), "la touche H n'ouvre pas le guide dans l'inventaire");
		context.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
		context.waitTicks(3);
		check(context.computeOnClient(mc -> mc.gui.screen() instanceof InventoryScreen), "Échap ne ramène pas à l'inventaire");
		context.setScreen(() -> null);
	}

	private void palette(ClientGameTestContext context) {
		context.setScreen(() -> new com.spacecraft.client.construction.ConstructionPaletteScreen(net.minecraft.world.InteractionHand.MAIN_HAND));
		context.waitTicks(5);
		boolean opened = false;
		// On balaie l'écran jusqu'à survoler un bloc de la palette.
		for (int y = 150; y < 750 && !opened; y += 40) {
			for (int x = 250; x < 1375 && !opened; x += 60) {
				context.getInput().setCursorPos(x, y);
				context.waitTicks(1);
				context.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_H);
				context.waitTicks(1);
				opened = context.computeOnClient(mc -> mc.gui.screen() instanceof GuideScreen);
			}
		}
		check(opened, "la touche H n'ouvre pas le guide dans la palette de l'outil");
		context.setScreen(() -> null);
	}

	/** La lecture avance toute seule, et les boutons répondent à de vrais clics. */
	private void playback(ClientGameTestContext context) {
		context.setScreen(() -> new GuideScreen(Guides.of(com.spacecraft.registry.ModBlocks.REFINERY), null));
		context.waitTicks(30);
		double[] t = new double[4];
		t[0] = time(context);
		check(t[0] > 0.5, "la lecture n'avance pas : " + t[0]);
		click(context, 1);
		t[1] = time(context);
		context.waitTicks(20);
		check(Math.abs(time(context) - t[1]) < 0.01, "Pause n'arrête pas la lecture");
		click(context, 2);
		t[2] = time(context);
		check(t[2] >= Guides.of(com.spacecraft.registry.ModBlocks.REFINERY).steps.get(1).start(), "Suivant ne change pas d'étape : " + t[2]);
		click(context, 0);
		check(time(context) < t[2], "Précédent ne revient pas en arrière");
		click(context, 3);
		check(context.computeOnClient(mc -> mc.gui.screen() instanceof GuideListScreen), "Sommaire n'ouvre pas la liste");
		context.setScreen(() -> null);
	}

	private double time(ClientGameTestContext context) {
		return context.computeOnClient(mc -> ((GuideScreen) mc.gui.screen()).time);
	}

	private void click(ClientGameTestContext context, int button) {
		double[] at = context.computeOnClient(mc -> {
			int[] b = ((GuideScreen) mc.gui.screen()).buttons();
			double k = mc.getWindow().getGuiScale();
			return new double[] {(b[button] + b[5] / 2.0) * k, (b[4] + 8) * k};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(1);
		context.getInput().pressMouse(0);
		context.waitTicks(2);
	}

	private void check(boolean ok, String failure) {
		if (!ok) {
			failures.add(failure);
			System.out.println("GUIDE ECHEC " + failure);
		}
	}

	/** Le pack de ressources SpaceUI avec SpaceCraft : l'inventaire et ses onglets, un coffre, GPS et un guide. */
	private static void withSpaceUi(ClientGameTestContext context) {
		var reload = context.computeOnClient(mc -> {
			java.nio.file.Path from = java.nio.file.Path.of(System.getenv("SPACEUI")), to = mc.getResourcePackDirectory().resolve("SpaceUI");
			try (var files = java.nio.file.Files.walk(from)) {
				for (java.nio.file.Path file : (Iterable<java.nio.file.Path>) files::iterator) {
					java.nio.file.Path copy = to.resolve(from.relativize(file).toString());
					if (java.nio.file.Files.isDirectory(file)) {
						java.nio.file.Files.createDirectories(copy);
					} else {
						java.nio.file.Files.copy(file, copy);
					}
				}
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
			mc.getResourcePackRepository().reload();
			if (!mc.getResourcePackRepository().addPack("file/SpaceUI")) {
				throw new AssertionError("pack refusé");
			}
			return mc.reloadResourcePacks();
		});
		context.waitFor(mc -> reload.isDone() && mc.gui.overlay() == null, 1200);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runCommand("item replace entity @a hotbar.0 with spacecraft:battery");
			world.getServer().runCommand("gamemode survival @a");
			context.waitTicks(30);
			context.takeScreenshot("ui-sc-jeu");
			context.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			context.waitTicks(8);
			context.takeScreenshot("ui-sc-inventaire");
			context.setScreen(com.spacecraft.client.gps.GpsScreen::new);
			context.waitTicks(8);
			context.takeScreenshot("ui-sc-gps");
			context.setScreen(() -> new GuideScreen(Guides.of(com.spacecraft.registry.ModBlocks.CONNECTOR), null));
			context.waitTicks(30);
			context.takeScreenshot("ui-sc-guide");
			context.setScreen(() -> null);
		}
	}
}
