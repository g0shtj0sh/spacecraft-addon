// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.essais;

import com.mojang.authlib.GameProfile;
import com.spacecraft.content.item.HandToolItem;
import com.spacecraft.content.item.ToolTarget;
import com.spacecraft.content.item.ToolTargets;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.paint.PaintGunSettings;
import com.spacecraft.registry.ModDataComponents;
import com.spacecraft.registry.ModItems;
import com.spacecraftpeinture.Peinture;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

final class Stage {
	private Stage() {
	}

	static ServerPlayer join(ServerLevel level, String name) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
		ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
		return player;
	}

	static BlockState block(String name) {
		Block block = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("spacecraft", name));
		check(BuiltInRegistries.BLOCK.getKey(block).getPath().equals(name), "bloc absent : " + name);
		BlockState state = block.defaultBlockState();
		return state.hasProperty(BuildStage.PROPERTY) ? state.setValue(BuildStage.PROPERTY, BuildStage.COMPLETE) : state;
	}

	static List<Block> machines() {
		List<Block> blocks = new ArrayList<>();
		for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(Peinture.PEIGNABLES)) {
			blocks.add(holder.value());
		}
		return blocks;
	}

	/** Pose une machine entière ; renvoie ses cases, la principale en tête. */
	static List<BlockPos> place(ServerLevel level, BlockPos main, BlockState state) {
		List<BlockPos> cells = new ArrayList<>(List.of(main));
		level.setBlock(main, state, 2 | 16);
		for (MultiCellBlock.Cell cell : MultiCellBlock.secondaries(state, main)) {
			level.setBlock(cell.pos(), cell.state(), 2 | 16);
			cells.add(cell.pos());
		}
		return cells;
	}

	/** Un coup de pistolet, par le même chemin que le clic d'un joueur. */
	static void shoot(ServerPlayer player, int paint, ToolTarget target) {
		ItemStack gun = new ItemStack(ModItems.PAINT_GUN);
		gun.set(ModDataComponents.PAINT_GUN, PaintGunSettings.DEFAULT.with(paint));
		player.setItemInHand(InteractionHand.MAIN_HAND, gun);
		ToolTargets.set(player, target);
		gun.getItem().onUseTick(player.level(), player, gun, HandToolItem.USE_DURATION);
	}

	static void check(boolean fine, String what) {
		if (!fine) {
			throw new AssertionError(what);
		}
	}
}
