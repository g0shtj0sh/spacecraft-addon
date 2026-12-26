// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.essais;

import static com.spacecraftpeinture.essais.Stage.check;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.content.item.PaintGunItem;
import com.spacecraft.content.item.ToolTarget;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.paint.Paint;
import com.spacecraft.paint.PaintFinish;
import com.spacecraft.paint.Paintable;
import com.spacecraft.paint.WorldPaintStore;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.assembly.ShipAssembler;
import com.spacecraft.ship.assembly.ShipDisassembler;
import com.spacecraft.ship.assembly.ShipOperationResult;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class ServerTrials {
	private static final int RED = Paint.of(0xD9480F, PaintFinish.STANDARD), CHROME = Paint.of(0x3366CC, PaintFinish.CHROME);

	private static ServerPlayer painter(GameTestHelper helper) {
		ServerPlayer player = Stage.join(helper.getLevel(), "Peintre");
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 6)));
		player.teleportTo(at.x, at.y, at.z);
		return player;
	}

	private static ToolTarget aim(BlockPos pos) {
		return new ToolTarget.World(pos, Direction.SOUTH, Vec3.atCenterOf(pos).add(0, 0, 0.5));
	}

	private static void all(ServerLevel level, List<BlockPos> cells, int paint, String what) {
		for (BlockPos cell : cells) {
			check(WorldPaintStore.get(level, cell) == paint, what + ", case " + cell + " : " + Integer.toHexString(WorldPaintStore.get(level, cell)));
		}
	}

	/** Chaque machine de la liste, visée sur n'importe quelle case : peinte en entier, repeinte, gommée ; la voisine ne change pas. */
	@GameTest(maxTicks = 100)
	public void everyMachine(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer player = painter(helper);
		List<Block> machines = Stage.machines();
		check(machines.size() == 34, "34 blocs attendus dans la liste, " + machines.size() + " trouvés");
		BlockPos main = helper.absolutePos(new BlockPos(3, 3, 3));
		int large = 0;
		for (Block machine : machines) {
			List<BlockPos> cells = Stage.place(level, main, machine.defaultBlockState().setValue(BuildStage.PROPERTY, BuildStage.COMPLETE));
			large += cells.size() > 1 ? 1 : 0;
			Stage.shoot(player, RED, aim(cells.getLast()));
			all(level, cells, RED, machine + " peinte");
			Stage.shoot(player, CHROME, aim(cells.getFirst()));
			all(level, cells, CHROME, machine + " repeinte");
			Stage.shoot(player, Paint.NONE, aim(cells.get(cells.size() / 2)));
			all(level, cells, Paint.NONE, machine + " gommée");
			Stage.shoot(player, RED, aim(main));
			cells.forEach(cell -> level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2 | 16));
			all(level, cells, Paint.NONE, machine + " cassée : sa peinture part avec elle");
		}
		check(large >= 10, "machines de plusieurs cases : " + large);
		level.getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	/** Deux réacteurs côte à côte, la pipette, un réacteur inachevé, et ce qui reste refusé ou inchangé. */
	@GameTest
	public void neighborsAndRefusals(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer player = painter(helper);
		List<BlockPos> one = Stage.place(level, helper.absolutePos(new BlockPos(1, 2, 2)), Stage.block("small_reactor"));
		List<BlockPos> two = Stage.place(level, helper.absolutePos(new BlockPos(5, 2, 2)), Stage.block("small_reactor"));
		Stage.shoot(player, CHROME, aim(one.getFirst()));
		all(level, one, CHROME, "premier réacteur");
		all(level, two, Paint.NONE, "second réacteur");
		player.setShiftKeyDown(true);
		Stage.shoot(player, RED, aim(one.getLast()));
		check(PaintGunItem.settings(player.getMainHandItem()).paint() == CHROME, "pipette sur une machine");
		all(level, one, CHROME, "la pipette ne peint pas");
		player.setShiftKeyDown(false);
		BlockPos armor = helper.absolutePos(new BlockPos(1, 5, 1));
		level.setBlock(armor, Stage.block("light_armor_block"), 2 | 16);
		level.setBlock(armor.east(), Stage.block("light_armor_block"), 2 | 16);
		Stage.shoot(player, RED, aim(armor));
		check(WorldPaintStore.get(level, armor) == RED && WorldPaintStore.get(level, armor.east()) == Paint.NONE, "les armures se peignent toujours une par une");
		BlockPos frame = helper.absolutePos(new BlockPos(5, 5, 1));
		level.setBlock(frame, Stage.block("gyroscope").setValue(BuildStage.PROPERTY, BuildStage.FRAME), 2 | 16);
		Stage.shoot(player, RED, aim(frame));
		check(WorldPaintStore.get(level, frame) == Paint.NONE, "une machine en construction ne se peint pas");
		check(!Paintable.accepts(Blocks.STONE.defaultBlockState()) && !Paintable.accepts(Stage.block("gatling_gun")), "le reste ne se peint pas");
		level.getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	/** Une station peinte devient un vaisseau : la peinture suit, et se change à bord, toute la machine d'un coup. */
	@GameTest
	public void aboard(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer player = painter(helper);
		BlockPos deck = helper.absolutePos(new BlockPos(1, 1, 1));
		for (BlockPos pos : BlockPos.betweenClosed(deck, deck.offset(5, 0, 5))) {
			level.setBlock(pos, Stage.block("light_armor_block"), 2 | 16);
		}
		List<BlockPos> cells = Stage.place(level, deck.offset(2, 1, 2), Stage.block("small_reactor"));
		Stage.shoot(player, RED, aim(cells.getFirst()));
		ShipOperationResult result = ShipAssembler.assemble(level, deck, player);
		check(result.success(), "assemblage : " + result.message().getString());
		ShipEntity ship = result.ship();
		List<BlockPos> local = cells.stream().map(cell -> cell.subtract(ship.getSeedOrigin())).toList();
		check(local.stream().allMatch(cell -> ship.getPaint(cell) == RED), "la peinture suit à l'assemblage");
		Stage.shoot(player, CHROME, new ToolTarget.Ship(ship.getId(), level.getGameTime(), local.getLast(), Direction.UP,
			Vec3.atCenterOf(local.getLast()).add(0, 0.5, 0)));
		check(local.stream().allMatch(cell -> ship.getPaint(cell) == CHROME), "repeint à bord, en entier");
		BlueprintData plan = BlueprintData.capture(UUID.randomUUID(), "Peint", player.getUUID(), "Peintre", 1L, ship.getStorage(), state -> false);
		int[] kept = {0};
		plan.forEachBlock((x, y, z, state) -> kept[0] += plan.getPaint(x, y, z) == CHROME ? 1 : 0);
		check(kept[0] == cells.size(), "cases peintes gardées par le plan : " + kept[0]);
		ShipOperationResult back = ShipDisassembler.disassemble(ship);
		check(back.success(), "désassemblage : " + back.message().getString());
		all(level, cells, CHROME, "la peinture suit au désassemblage");
		level.getServer().getPlayerList().remove(player);
		helper.succeed();
	}
}
