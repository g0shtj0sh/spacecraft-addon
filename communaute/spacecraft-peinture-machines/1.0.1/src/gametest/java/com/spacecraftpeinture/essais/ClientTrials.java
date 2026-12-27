// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.essais;

import static com.spacecraftpeinture.essais.Stage.check;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.client.paint.ClientWorldPaint;
import com.spacecraft.client.preview.PreviewMesh;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.paint.Paint;
import com.spacecraft.paint.PaintFinish;
import com.spacecraft.paint.WorldPaintStore;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.assembly.ShipAssembler;
import com.spacecraft.ship.assembly.ShipOperationResult;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;

/** Ce que voit un joueur : chaque machine nue puis peinte, les finitions, à bord, et le monde rouvert. */
public final class ClientTrials implements FabricClientGameTest {
	private static final int[] COLORS = {0xE8641A, 0x1C86D8, 0x2E9A4B, 0xC41C1C, 0x7434C4, 0xE0B020, 0xF2F2F2};
	private static final BlockPos ORIGIN = new BlockPos(0, -58, 100);
	private static final int PER_VIEW = 6, STEP = 6;

	/** {@code -Dpeinture.vues=machines|finitions|bord|proche0..proche3} : une partie des captures, pour les prendre en parallèle ; sans elle, toutes. */
	private static boolean part(String name) {
		String only = System.getProperty("peinture.vues", "");
		return only.isEmpty() || only.equals(name);
	}

	private static void look(ClientGameTestContext context, TestSingleplayerContext world, Vec3 eye, Vec3 at, String shot) {
		Vec3 d = at.subtract(eye);
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
		world.getServer().runOnServer(server -> {
			ServerPlayer me = server.getPlayerList().getPlayers().getFirst();
			me.teleportTo(me.level(), eye.x, eye.y - me.getEyeHeight(), eye.z, Set.of(), yaw, pitch, true);
		});
		// Attente bornée : fenêtre masquée, le jeu peut ne jamais annoncer tous ses chunks.
		context.waitTicks(20);
		for (int i = 0; i < 100 && !context.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections()); i++) {
			context.waitTick();
		}
		context.waitTicks(10);
		context.takeScreenshot(TestScreenshotOptions.of(shot).withSize(1600, 900));
	}

	/** Une machine sur {@code of}, de près : d'origine, orange, bleue et blanche. */
	private static void closeUps(ClientGameTestContext context, TestSingleplayerContext world, int first, int of) {
		int[] colors = {0, 0xE8641A, 0x1C4FB0, 0xF2F2F2};
		int count = world.getServer().computeOnServer(server -> Stage.machines().size());
		for (int i = first; i < count; i += of) {
			int index = i;
			List<BlockPos> cells = new ArrayList<>();
			int[] size = world.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				BlockState state = Stage.machines().get(index).defaultBlockState().setValue(BuildStage.PROPERTY, BuildStage.COMPLETE);
				BlockPos main = ORIGIN.offset(20, 12, 60);
				List<BlockPos> one = Stage.place(level, main, state);
				cells.addAll(one);
				int x0 = one.stream().mapToInt(BlockPos::getX).min().getAsInt(), x1 = one.stream().mapToInt(BlockPos::getX).max().getAsInt() + 1;
				int y0 = one.stream().mapToInt(BlockPos::getY).min().getAsInt(), y1 = one.stream().mapToInt(BlockPos::getY).max().getAsInt() + 1;
				int z0 = one.stream().mapToInt(BlockPos::getZ).min().getAsInt();
				for (int c = 1; c < colors.length; c++) {
					int paint = Paint.of(colors[c], PaintFinish.STANDARD);
					List<BlockPos> next = Stage.place(level, main.offset(c * (x1 - x0 + 1), 0, 0), state);
					cells.addAll(next);
					WorldPaintStore.setAll(level, next, pos -> paint);
				}
				return new int[] {x0, y0, z0, x1 - x0, y1 - y0};
			});
			double width = colors.length * (size[3] + 1) - 1, middle = size[0] + width / 2, far = Math.max(width * 0.42, size[4] * 0.9) + 0.6;
			context.waitTicks(20); // Le temps que toutes les sections touchées soient redessinées.
			String name = world.getServer().computeOnServer(server -> Stage.machines().get(index).getDescriptionId().replaceAll(".*\\.", ""));
			look(context, world, new Vec3(middle - width * 0.12, size[1] + size[4] * 0.5 + far * 0.35, size[2] - far), new Vec3(middle, size[1] + size[4] * 0.45, size[2] + 0.5),
				"50_" + name);
			world.getServer().runOnServer(server -> cells.forEach(pos -> server.overworld().setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16)));
			context.waitTicks(4);
		}
	}

	/** L'aperçu 3D d'un plan montre les six couleurs posées à bord. */
	private static void preview(BlueprintData plan, PreviewMesh mesh) {
		check(plan.hasPaint() && !mesh.tooDetailed(), "plan peint");
		try {
			Field field = PreviewMesh.class.getDeclaredField("colors");
			field.setAccessible(true);
			int[] colors = (int[]) field.get(mesh);
			for (int i = 0; i < 6; i++) {
				int color = 0xFF000000 | COLORS[i];
				check(Arrays.stream(colors).anyMatch(quad -> quad == color), "couleur absente de l'aperçu : " + Integer.toHexString(color));
			}
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static Vec3 at(double x, double y, double z) {
		return Vec3.atLowerCornerOf(ORIGIN).add(x, y, z);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
			mc.options.renderDistance().set(8);
		});
		TestWorldSave save;
		List<BlockPos> painted = new ArrayList<>();
		int machines;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			world.getServer().runCommand("gamemode spectator @a");
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("gamerule spawn_mobs false");
			world.getServer().runCommand("forceload add -16 0 143 47");
			world.getServer().runCommand("forceload add -16 48 143 303");
			look(context, world, at(20, 10, -14), at(20, 2, 0), "00_vide");
			machines = world.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				List<Block> all = Stage.machines();
				for (int i = 0; i < all.size(); i++) {
					BlockState state = all.get(i).defaultBlockState().setValue(BuildStage.PROPERTY, BuildStage.COMPLETE);
					int x = i % PER_VIEW * STEP, z = i / PER_VIEW * 30;
					Stage.place(level, ORIGIN.offset(x, 7, z + 3), state);
					painted.addAll(Stage.place(level, ORIGIN.offset(x, 1, z), state));
					int color = COLORS[i % COLORS.length];
					WorldPaintStore.setAll(level, Stage.place(level, ORIGIN.offset(x, 1, z), state), pos -> Paint.of(color, PaintFinish.STANDARD));
				}
				// Les seize finitions, sur un réacteur et un propulseur chacune.
				for (PaintFinish finish : PaintFinish.values()) {
					int x = finish.ordinal() % 8 * 5, y = finish.ordinal() / 8 * 6 + 1;
					for (String name : List.of("small_reactor", "refinery")) {
						int paint = Paint.of(finish == PaintFinish.NEON ? 0x35D2FF : 0xE8641A, finish);
						WorldPaintStore.setAll(level, Stage.place(level, ORIGIN.offset(x, y, name.equals("refinery") ? -60 : -90), Stage.block(name)), pos -> paint);
					}
				}
				return all.size();
			});
			context.waitTicks(10);
			for (int row = 0; part("machines") && row * PER_VIEW < machines; row++) {
				look(context, world, at(15.5, 7, row * 30 - 14), at(15.5, 4.5, row * 30), "1" + row + "_machines");
				int z = ORIGIN.getZ() + row * 30;
				context.runOnClient(mc -> painted.stream().filter(pos -> Math.abs(pos.getZ() - z) < 12).forEach(pos ->
					check(Paint.isPainted(ClientWorldPaint.get(pos)), "le client devrait voir la peinture en " + pos)));
			}
			if (part("finitions")) {
				look(context, world, at(18, 8, -104), at(18, 4.5, -90), "20_finitions_reacteur");
				look(context, world, at(18, 8, -74), at(18, 4.5, -60), "21_finitions_raffinerie");
			}
			for (int i = 0; i < 4; i++) {
				if (part("proche" + i)) {
					closeUps(context, world, i, 4);
				}
			}
			if (!part("bord")) {
				return;
			}
			// À bord d'un vaisseau tourné.
			BlueprintData plan = world.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				BlockPos deck = ORIGIN.offset(60, 6, 0);
				for (BlockPos pos : BlockPos.betweenClosed(deck, deck.offset(23, 0, 6))) {
					level.setBlock(pos, Stage.block("light_armor_block"), 2 | 16);
				}
				String[] names = {"small_reactor", "ion_thruster", "atmospheric_thruster", "battery", "refinery", "oxygen_tank"};
				PaintFinish[] finishes = {PaintFinish.STANDARD, PaintFinish.STANDARD, PaintFinish.STANDARD, PaintFinish.GLOSSY, PaintFinish.CARBON, PaintFinish.STANDARD};
				for (int i = 0; i < names.length; i++) {
					int paint = Paint.of(COLORS[i], finishes[i]);
					WorldPaintStore.setAll(level, Stage.place(level, deck.offset(1 + i * 3, 1, 2), Stage.block(names[i])), pos -> paint);
				}
				WorldPaintStore.setAll(level, Stage.place(level, deck.offset(21, 2, 3), Stage.block("large_reactor")), pos -> Paint.of(COLORS[0], PaintFinish.STANDARD));
				ShipOperationResult result = ShipAssembler.assemble(level, deck);
				check(result.success(), "assemblage : " + result.message().getString());
				ShipEntity ship = result.ship();
				ship.setAnchored(true);
				ship.setPose(ship.getTransform().position(), new Quaterniond().rotationY(0.3));
				return BlueprintData.capture(UUID.randomUUID(), "Peint", null, "", 1L, ship.getStorage(), state -> false);
			});
			context.runOnClient(mc -> preview(plan, PreviewMesh.build(plan, mc.getModelManager().getBlockStateModelSet(), mc.getBlockColors(), PreviewMesh.MAX_QUADS)));
			context.waitTicks(40);
			look(context, world, at(72, 14, -11), at(72, 7, 3), "30_a_bord");
			look(context, world, at(69, 13, 16), at(69, 7, 3), "31_a_bord_arriere");
		}
		try (TestSingleplayerContext world = save.open()) {
			context.waitTicks(40);
			look(context, world, at(15.5, 7, -14), at(15.5, 4.5, 0), "40_rouvert");
			context.runOnClient(mc -> check(Paint.isPainted(ClientWorldPaint.get(painted.getFirst())), "la peinture devrait survivre à la sauvegarde"));
		}
	}
}
