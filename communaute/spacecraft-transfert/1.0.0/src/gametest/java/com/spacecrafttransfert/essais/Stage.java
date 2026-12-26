// SpaceCraft Transfert - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecrafttransfert.essais;

import com.mojang.authlib.GameProfile;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.mech.JointBaseBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.assembly.ShipAssembler;
import com.spacecraft.ship.assembly.ShipOperationResult;
import com.spacecraft.ship.grid.ShipBlockEntityHost;
import com.spacecraft.ship.joint.JointHeads;
import com.spacecrafttransfert.Offers;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** De quoi monter une scène d'essai : des joueurs connectés sans client, et de vrais vaisseaux assemblés par SpaceCraft. */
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
		return block.defaultBlockState();
	}

	/** Une dalle de 3 × 3 en armure, avec {@code extra} posé au centre, assemblée au nom du joueur. */
	static ShipEntity build(ServerLevel level, BlockPos corner, ServerPlayer owner, String extra) {
		for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(2, 0, 2))) {
			level.setBlockAndUpdate(pos, block("light_armor_block"));
		}
		if (extra != null) {
			level.setBlockAndUpdate(corner.offset(1, 1, 1), block(extra));
		}
		ShipOperationResult result = ShipAssembler.assemble(level, corner, owner);
		check(result.success(), "assemblage refusé : " + result.message().getString());
		return result.ship();
	}

	/** Pose la tête du rotor d'un vaisseau, comme le fait SpaceCraft pour un plan imprimé. */
	static void addHead(ShipEntity ship) {
		ShipBlockEntityHost host = ship.blockEntityHost();
		for (SEBlockEntity part : List.copyOf(host.blockEntities())) {
			if (part instanceof JointBaseBlockEntity base && !base.hasHead()) {
				base.updateFunctional(host.context());
				JointHeads.Result result = JointHeads.spawnFree(base, host.context());
				check(result == JointHeads.Result.SPAWNED, "tête de rotor : " + result);
			}
		}
	}

	static void check(boolean fine, String what) {
		if (!fine) {
			throw new AssertionError(what);
		}
	}

	static String key(Component message) {
		return message.getContents() instanceof TranslatableContents text ? text.getKey().replace("spacecraft_transfert.", "") : message.getString();
	}

	static void expect(Offers.Result result, boolean good, String key) {
		check(result.good() == good && key(result.message()).equals(key), "attendu " + key + ", obtenu " + key(result.message()));
	}
}
