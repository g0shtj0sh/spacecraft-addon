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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;

/** Ce que voit un joueur : chaque machine nue puis peinte, les finitions, à bord, et le monde rouvert. */
public final class ClientTrials implements FabricClientGameTest {
	private static final int[] COLORS = {0xE8641A, 0x1C86D8, 0x2E9A4B, 0xC41C1C, 0x7434C4, 0xE0B020, 0xF2F2F2};
	private static final BlockPos ORIGIN = new BlockPos(0, -58, 100);
	private static final int PER_VIEW = 6, STEP = 6;

	/** {@code -Dpeinture.vues=machines|finitions|bord} : une partie des captures, pour les prendre en parallèle ; sans elle, toutes. */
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
			if (!part("bord")) {
				return;
			}
			// À bord d'un vaisseau tourné.
			BlueprintData plan = world.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				BlockPos deck = ORIGIN.offset(60, 6, 0);
				for (BlockPos pos : BlockPos.betweenClosed(deck, deck.offset(17, 0, 6))) {
					level.setBlock(pos, Stage.block("light_armor_block"), 2 | 16);
				}
				String[] names = {"small_reactor", "ion_thruster", "atmospheric_thruster", "battery", "refinery", "oxygen_tank"};
				PaintFinish[] finishes = {PaintFinish.STANDARD, PaintFinish.STANDARD, PaintFinish.STANDARD, PaintFinish.GLOSSY, PaintFinish.CARBON, PaintFinish.STANDARD};
				for (int i = 0; i < names.length; i++) {
					int paint = Paint.of(COLORS[i], finishes[i]);
					WorldPaintStore.setAll(level, Stage.place(level, deck.offset(1 + i * 3, 1, 2), Stage.block(names[i])), pos -> paint);
				}
				ShipOperationResult result = ShipAssembler.assemble(level, deck);
				check(result.success(), "assemblage : " + result.message().getString());
				ShipEntity ship = result.ship();
				ship.setAnchored(true);
				ship.setPose(ship.getTransform().position(), new Quaterniond().rotationY(0.3));
				return BlueprintData.capture(UUID.randomUUID(), "Peint", null, "", 1L, ship.getStorage(), state -> false);
			});
			context.runOnClient(mc -> preview(plan, PreviewMesh.build(plan, mc.getModelManager().getBlockStateModelSet(), mc.getBlockColors(), PreviewMesh.MAX_QUADS)));
			context.waitTicks(40);
			look(context, world, at(69, 13, -9), at(69, 7, 3), "30_a_bord");
			look(context, world, at(69, 13, 16), at(69, 7, 3), "31_a_bord_arriere");
		}
		try (TestSingleplayerContext world = save.open()) {
			context.waitTicks(40);
			look(context, world, at(15.5, 7, -14), at(15.5, 4.5, 0), "40_rouvert");
			context.runOnClient(mc -> check(Paint.isPainted(ClientWorldPaint.get(painted.getFirst())), "la peinture devrait survivre à la sauvegarde"));
		}
	}
}
