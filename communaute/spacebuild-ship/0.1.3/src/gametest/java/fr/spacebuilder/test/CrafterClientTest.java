package fr.spacebuilder.test;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import com.spacecraft.content.blockentity.BatteryBlockEntity;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.ComponentSource;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.spacebuilder.CrafterBlocks;
import fr.spacebuilder.CrafterConfig;
import fr.spacebuilder.CrafterStatus;
import fr.spacebuilder.ShipCrafterBlockEntity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Une vraie partie : un plan, un projecteur alimenté, des conteneurs, et le Crafteur qui construit tout. */
public final class CrafterClientTest implements FabricClientGameTest {
	private static final BlockPos HOME = new BlockPos(0, -60, 0);
	private static final BlockPos PROJECTOR = new BlockPos(2, -60, 0);
	private static final BlockPos[] CARGO = {new BlockPos(-1, -60, 0), new BlockPos(-1, -60, 1)};
	private ClientGameTestContext context;
	private TestSingleplayerContext world;
	private final List<String> failures = new ArrayList<>();
	private BlueprintData plan;
	private int placed;

	@Override
	public void runTest(ClientGameTestContext given) {
		context = given;
		context.getInput().resizeWindow(1280, 720);
		TestWorldSave save;
		try (TestSingleplayerContext single = context.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
			world = single;
			for (String rule : new String[] {"send_command_feedback false", "log_admin_commands false", "advance_time false", "advance_weather false"}) {
				command("gamerule " + rule);
			}
			command("time set noon");
			command("gamemode creative @a");
			context.waitTicks(40);
			if ("photo".equals(System.getenv("CRAFT_TEST"))) {
				photos();
				return;
			}
			buildWithTool();
			scene();
			edgeCases();
			construction();
			// Une deuxième construction laissée en cours, pour le rechargement.
			server(level -> {
				((ProjectorBlockEntity) level.getBlockEntity(PROJECTOR)).setOffset(new BlockPos(1, -1, -24));
				return null;
			});
			context.waitTicks(30);
			charge();
			CrafterConfig.setTimeMultiplier(1.5);
			give(needs(), null, false);
			crafter(c -> { c.setRunning(true); return null; });
			context.waitTicks(80);
			placed = stages()[0];
			save = world.getWorldSave();
		}
		try (TestSingleplayerContext again = save.open()) {
			world = again;
			context.waitTicks(60);
			charge();
			boolean running = crafter(ShipCrafterBlockEntity::isRunning);
			CrafterConfig.setTimeMultiplier(0.05);
			context.waitTicks(80);
			int now = stages()[0];
			System.out.println("CRAFT rechargement : en marche=" + running + " blocs " + placed + " -> " + now);
			check(running && now > placed && placed > 0, "la construction ne reprend pas après un rechargement (" + placed + " -> " + now + ")");
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("SpaceBuilder : " + String.join(" | ", failures));
		}
	}

	/** Le Crafteur est dans la palette de l'outil, et se construit pièce par pièce comme les autres blocs. */
	private void buildWithTool() {
		String result = server(level -> {
			if (!ConstructionDefinitions.isInPalette(CrafterBlocks.CRAFTER)) {
				return "absent de la palette de l'outil";
			}
			BlockPos pos = new BlockPos(20, -60, 20);
			GridContext grid = StaticGridManager.get(level).contextAt(pos);
			Bag bag = new Bag();
			ConstructionDefinition def = ConstructionDefinitions.get(CrafterBlocks.CRAFTER);
			ConstructionService.PlaceResult placed = ConstructionService.placeFrame(grid, pos, CrafterBlocks.CRAFTER.defaultBlockState(), bag, null, ItemStack.EMPTY);
			if (!placed.placed()) {
				return "carcasse refusée";
			}
			int cells = 0;
			for (BlockPos cell : BlockPos.betweenClosed(pos, pos.offset(1, 0, 1))) {
				cells += level.getBlockState(cell).is(CrafterBlocks.CRAFTER) && BuildStage.of(level.getBlockState(cell)) == BuildStage.FRAME ? 1 : 0;
			}
			if (cells != 4) {
				return "la carcasse ne fait pas 2x2 (" + cells + " cases)";
			}
			ConstructionService.weld(grid, pos, bag, def.maxIntegrity() * 2.0F);
			System.out.println("CRAFT outil : " + bag.taken);
			return !BuildStage.isComplete(level.getBlockState(pos)) ? "la soudure ne le termine pas"
				: bag.taken.values().stream().mapToInt(Integer::intValue).sum() != def.unitCount() ? "mauvais compte de pièces" : "";
		});
		check(result.isEmpty(), "construction à l'outil : " + result);
	}

	private void scene() {
		plan = ship();
		server(level -> {
			level.setBlock(HOME, CrafterBlocks.CRAFTER.defaultBlockState(), 3);
			level.setBlock(PROJECTOR, ModBlocks.PROJECTOR.defaultBlockState(), 3);
			level.setBlock(PROJECTOR.east(), ModBlocks.BATTERY.defaultBlockState(), 3);
			for (BlockPos pos : CARGO) {
				level.setBlock(pos, ModBlocks.LARGE_CARGO_CONTAINER.defaultBlockState(), 3);
			}
			return null;
		});
		context.waitTicks(10);
		charge();
		CrafterStatus empty = peek();
		check(empty == CrafterStatus.NO_PLAN, "sans plan, l'écran dit " + empty);
		server(level -> {
			ProjectorBlockEntity projector = (ProjectorBlockEntity) level.getBlockEntity(PROJECTOR);
			projector.setPlan(plan);
			projector.setOffset(new BlockPos(1, -1, -9));
			return null;
		});
		context.waitTicks(30);
		charge();
		CrafterStatus ready = peek();
		check(ready == CrafterStatus.READY, "avec un plan, l'écran dit " + ready);
	}

	/** Pause, manque de conteneur garni, et plan qui ne touche rien. */
	private void edgeCases() {
		server(level -> {
			((ProjectorBlockEntity) level.getBlockEntity(PROJECTOR)).setOffset(new BlockPos(1, 12, -9));
			return null;
		});
		context.waitTicks(25);
		give(needs(), null, false);
		CrafterConfig.setTimeMultiplier(0.06);
		crafter(c -> { c.setRunning(true); return null; });
		context.waitTicks(60);
		CrafterStatus floating = crafter(ShipCrafterBlockEntity::status);
		check(floating == CrafterStatus.UNREACHABLE && !crafter(ShipCrafterBlockEntity::isRunning), "un plan en l'air donne " + floating);
		server(level -> {
			((ProjectorBlockEntity) level.getBlockEntity(PROJECTOR)).setOffset(new BlockPos(1, -1, -9));
			return null;
		});
		context.waitTicks(25);
		charge();
		CrafterConfig.setTimeMultiplier(1.5);
		crafter(c -> { c.setRunning(true); return null; });
		context.waitTicks(50);
		crafter(c -> { c.setRunning(false); return null; });
		context.waitTicks(5);
		int paused = stages()[0];
		context.waitTicks(40);
		check(paused > 0 && stages()[0] == paused, "la pause n'arrête pas la construction");
		System.out.println("CRAFT cas : en l'air=" + floating + ", pause à " + paused + " blocs");
		// On repart de zéro, conteneurs vides.
		server(level -> {
			for (BlockPos pos : CARGO) {
				((Container) level.getBlockEntity(pos)).clearContent();
			}
			((ProjectorBlockEntity) level.getBlockEntity(PROJECTOR)).projection().forEachCell((pos, cell) ->
				level.setBlock(pos.immutable(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3));
			return null;
		});
		context.waitTicks(60);
	}

	private void construction() {
		// Tout sauf une sorte de pièce : le Crafteur doit s'arrêter et le dire.
		Map<Item, Integer> needs = needs();
		System.out.println("CRAFT besoins : " + needs);
		Item held = com.spacecraft.registry.ModItems.COMPUTER;
		give(needs, held, false);
		look(1, -58, 3.5, 180, 20);
		open();
		context.waitTicks(15);
		check(context.computeOnClient(mc -> mc.gui.screen() != null), "l'écran du Crafteur ne s'ouvre pas");
		context.takeScreenshot("01-ecran-pret");
		context.setScreen(() -> null);
		look(7.5, -56.5, 9.5, 150, 14);

		// À vitesse normale : le temps suit bien la soudeuse, fois 1,5.
		crafter(c -> { c.setRunning(true); return null; });
		context.waitTicks(20);
		double before = crafter(ShipCrafterBlockEntity::remainingWork);
		long start = server(ServerLevel::getGameTime);
		context.waitTicks(120);
		double spent = before - crafter(ShipCrafterBlockEntity::remainingWork);
		long ticks = server(ServerLevel::getGameTime) - start;
		System.out.println("CRAFT vitesse : " + spent + " de travail en " + ticks + " ticks, " + crafter(ShipCrafterBlockEntity::status));
		check(Math.abs(spent * 1.5 / ticks - 1.0) < 0.12, "le temps ne suit pas le multiplicateur (" + spent * 1.5 / ticks + ")");
		context.takeScreenshot("02-structure");

		CrafterConfig.setTimeMultiplier(0.06);
		boolean checkedOrder = false, waited = false;
		int shot = 3, lastStep = 0;
		for (int i = 0; i < 400; i++) {
			context.waitTicks(4);
			charge();
			int step = crafter(ShipCrafterBlockEntity::step);
			CrafterStatus status = crafter(ShipCrafterBlockEntity::status);
			if (step == 1 && !checkedOrder) {
				checkedOrder = true;
				int[] stages = stages();
				System.out.println("CRAFT après la structure : posés=" + stages[0] + "/" + stages[2] + " finis=" + stages[1]);
				check(stages[0] == stages[2], "des blocs manquent après l'étape de structure");
			}
			if (step != lastStep && crafter(ShipCrafterBlockEntity::isRunning)) {
				System.out.println("CRAFT étape " + step + " au tour " + i);
				lastStep = step;
				context.takeScreenshot("0" + Math.min(9, shot++) + "-etape-" + step);
			}
			if (status == CrafterStatus.MISSING && !waited) {
				waited = true;
				look(1, -58, 3.5, 180, 20);
				open();
				context.waitTicks(12);
				context.takeScreenshot("20-ecran-manque");
				context.setScreen(() -> null);
				look(7.5, -56.5, 9.5, 150, 14);
				give(needs, held, true);
			}
			if (status == CrafterStatus.DONE) {
				break;
			}
		}
		context.waitTicks(20);
		int[] stages = stages();
		System.out.println("CRAFT fin : " + crafter(ShipCrafterBlockEntity::status) + " finis=" + stages[1] + "/" + stages[2] + " restes=" + left());
		check(checkedOrder, "la construction n'a jamais dépassé la structure");
		check(waited, "le Crafteur n'a pas signalé la pièce manquante");
		check(stages[1] == stages[2], "vaisseau incomplet : " + stages[1] + "/" + stages[2]);
		check(left().isEmpty(), "les pièces ne sont pas utilisées au plus juste : " + left());
		context.takeScreenshot("30-fini");
		look(1, -58, 3.5, 180, 20);
		open();
		context.waitTicks(12);
		context.takeScreenshot("31-ecran-fini");
		context.setScreen(() -> null);
	}

	/** Gros plans du bras et de l'écran. */
	private void photos() {
		context.runOnClient(mc -> {
			mc.getLanguageManager().setSelected("fr_fr");
			mc.options.languageCode = "fr_fr";
			mc.reloadResourcePacks();
		});
		context.waitTicks(20);
		context.waitFor(mc -> mc.gui.overlay() == null, 1200);
		command("item replace entity @a hotbar.0 with spacebuilder:ship_crafter");
		scene();
		Map<Item, Integer> needs = needs();
		give(needs, com.spacecraft.registry.ModItems.COMPUTER, false);
		command("gamemode spectator @a");
		look(-2.6, -57.2, 4.2, -138, 18);
		context.takeScreenshot("a-repos");
		crafter(c -> { c.setRunning(true); return null; });
		look(4.4, -57.0, 3.6, 128, 12);
		for (int i = 0; i < 4; i++) {
			context.waitTicks(17);
			context.takeScreenshot("b-soude-" + i);
		}
		look(-3.5, -56.6, -1.5, -112, 16);
		for (int i = 0; i < 8; i++) {
			context.waitTicks(3);
			context.takeScreenshot("m-mouvement-" + i);
		}
		for (int i = 0; i < 2; i++) {
			context.waitTicks(23);
			context.takeScreenshot("c-dos-" + i);
		}
		command("gamemode creative @a");
		look(1, -58, 3.5, 180, 20);
		open();
		context.waitTicks(15);
		context.takeScreenshot("d-ecran");
		context.setScreen(() -> null);
		CrafterConfig.setTimeMultiplier(0.05);
		context.waitTicks(260);
		charge();
		open();
		context.waitTicks(15);
		context.takeScreenshot("e-ecran-manque");
		context.setScreen(() -> null);
		System.out.println("CRAFT photo : " + crafter(ShipCrafterBlockEntity::status));
	}

	private Map<Item, Integer> needs() {
		Map<Item, Integer> needs = new LinkedHashMap<>();
		plan.forEachBlock((x, y, z, state) -> {
			if (!MultiCellBlock.isSecondary(state)) {
				ConstructionDefinition def = ConstructionDefinitions.get(state);
				for (int i = 0; i < def.unitCount(); i++) {
					needs.merge(def.unit(i), 1, Integer::sum);
				}
			}
		});
		return needs;
	}

	/** Un petit vaisseau à nous : coque, verrière, moteurs, cargo, gyroscope. */
	static BlueprintData ship() {
		ShipBlockStorage blocks = new ShipBlockStorage();
		BlockState hull = ModBlocks.LIGHT_ARMOR_BLOCK.defaultBlockState(), hard = ModBlocks.HEAVY_ARMOR_BLOCK.defaultBlockState();
		for (int z = 0; z < 9; z++) {
			int half = z < 2 ? 1 : 2;
			for (int x = -half; x <= half; x++) {
				for (int y = 0; y < 3; y++) {
					boolean shell = Math.abs(x) == half || y == 0 || y == 2 || z == 0 || z == 8;
					if (shell && !(y == 2 && half == 2 && Math.abs(x) == 2)) {
						boolean glass = y > 0 && z < 4 && z > 0 && Math.abs(x) < 2 + (y == 1 ? 1 : 0);
						blocks.setBlockState(new BlockPos(x + 5, y, z), glass ? ModBlocks.WINDOW_BLOCK.defaultBlockState() : z == 6 ? hard : hull);
					}
				}
			}
		}
		for (int z = 4; z < 8; z++) {
			for (int w = 3; w <= (z > 5 ? 5 : 4); w++) {
				blocks.setBlockState(new BlockPos(5 + w, 0, z), w == 5 ? hard : hull);
				blocks.setBlockState(new BlockPos(5 - w, 0, z), w == 5 ? hard : hull);
			}
		}
		blocks.setBlockState(new BlockPos(5, 1, 7), ModBlocks.SMALL_CARGO_CONTAINER.defaultBlockState());
		blocks.setBlockState(new BlockPos(5, 1, 5), ModBlocks.GYROSCOPE.defaultBlockState());
		blocks.setBlockState(new BlockPos(5, 1, 6), ModBlocks.INTERIOR_LIGHT.defaultBlockState());
		blocks.setBlockState(new BlockPos(5, 3, 6), ModBlocks.ANTENNA.defaultBlockState()
			.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, net.minecraft.core.Direction.UP));
		return BlueprintData.capture(UUID.randomUUID(), "Libellule", null, "Test", 0L, blocks, state -> false);
	}

	// ---------------------------------------------------------------- outils

	private void give(Map<Item, Integer> needs, Item special, boolean onlySpecial) {
		server(level -> {
			int slot = 0;
			for (Map.Entry<Item, Integer> need : needs.entrySet()) {
				if (need.getKey() == special != onlySpecial) {
					continue;
				}
				for (int rest = need.getValue(); rest > 0; ) {
					ItemStack stack = new ItemStack(need.getKey());
					stack.setCount(Math.min(rest, stack.getMaxStackSize()));
					rest -= stack.getCount();
					while (true) {
						Container cargo = (Container) level.getBlockEntity(CARGO[slot / 27]);
						if (cargo.getItem(slot % 27).isEmpty()) {
							cargo.setItem(slot++ % 27, stack);
							break;
						}
						slot++;
					}
				}
			}
			return null;
		});
	}

	private String left() {
		return server(level -> {
			StringBuilder text = new StringBuilder();
			for (BlockPos pos : CARGO) {
				Container cargo = (Container) level.getBlockEntity(pos);
				for (int i = 0; i < cargo.getContainerSize(); i++) {
					if (!cargo.getItem(i).isEmpty()) {
						text.append(cargo.getItem(i)).append(' ');
					}
				}
			}
			return text.toString();
		});
	}

	/** Blocs posés, blocs finis, blocs du plan. */
	private int[] stages() {
		return server(level -> {
			ProjectorBlockEntity projector = (ProjectorBlockEntity) level.getBlockEntity(PROJECTOR);
			int[] counts = new int[3];
			projector.projection().forEachCell((pos, cell) -> {
				counts[2]++;
				BlockState real = level.getBlockState(pos);
				if (real.is(cell.projected().getBlock())) {
					counts[0]++;
					counts[1] += BuildStage.isComplete(real) ? 1 : 0;
				}
			});
			return counts;
		});
	}

	private void charge() {
		server(level -> {
			if (level.getBlockEntity(PROJECTOR.east()) instanceof BatteryBlockEntity battery) {
				battery.setStored(battery.capacity());
			}
			return null;
		});
	}

	private CrafterStatus peek() {
		open();
		context.waitTicks(10);
		CrafterStatus status = crafter(ShipCrafterBlockEntity::status);
		context.setScreen(() -> null);
		context.waitTicks(3);
		return status;
	}

	private void open() {
		world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst()
			.openMenu((ShipCrafterBlockEntity) server.overworld().getBlockEntity(HOME)));
		context.waitTicks(3);
	}

	private void look(double x, double y, double z, float yaw, float pitch) {
		world.getServer().runOnServer(server -> {
			var player = server.getPlayerList().getPlayers().getFirst();
			player.getAbilities().flying = true;
			player.onUpdateAbilities();
			player.teleportTo(server.overworld(), x, y, z, java.util.Set.of(), yaw, pitch, false);
		});
		context.waitTicks(10);
	}

	private <T> T crafter(Function<ShipCrafterBlockEntity, T> question) {
		return server(level -> question.apply((ShipCrafterBlockEntity) level.getBlockEntity(HOME)));
	}

	private <T> T server(Function<ServerLevel, T> question) {
		return world.getServer().computeOnServer(server -> question.apply(server.overworld()));
	}

	private void command(String command) {
		world.getServer().runCommand(command);
	}

	private void check(boolean ok, String failure) {
		if (!ok) {
			failures.add(failure);
			System.out.println("CRAFT ECHEC " + failure);
		}
	}

	private static final class Bag implements ComponentSource {
		private final Map<Item, Integer> taken = new LinkedHashMap<>();

		@Override
		public boolean tryTake(Item item) {
			taken.merge(item, 1, Integer::sum);
			return true;
		}

		@Override
		public boolean canAccept(Item item) {
			return true;
		}

		@Override
		public void reserve(Item item) {
		}

		@Override
		public void commit() {
		}

		@Override
		public boolean infinite() {
			return false;
		}

		@Override
		public boolean receivesItems() {
			return false;
		}
	}
}
