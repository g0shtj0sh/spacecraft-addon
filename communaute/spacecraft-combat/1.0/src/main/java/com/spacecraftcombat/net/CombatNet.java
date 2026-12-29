package com.spacecraftcombat.net;

import com.spacecraft.logic.LogicPermissions;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.seat.SeatSession;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.control.CommandPost;
import com.spacecraftcombat.control.Domain;
import com.spacecraftcombat.control.FireControl;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Paquets de l'addon. */
public final class CombatNet {
	private CombatNet() {
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(EffectsPayload.TYPE, EffectsPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(HudPayload.TYPE, HudPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(DamagePayload.TYPE, DamagePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(CommandPayload.TYPE, CommandPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(CommandPayload.TYPE, (payload, context) -> receive(context.player(), payload));
	}

	/** Point d'entrée unique, aussi utilisé par les essais. Vrai si l'ordre est accepté. */
	public static boolean receive(ServerPlayer player, CommandPayload payload) {
		SeatSession seat = SeatSession.of(player);
		if (seat == null || !(seat.ship() instanceof ShipEntity ship) || !(ship.level() instanceof ServerLevel level)) {
			return false;
		}
		Domain domain = FireControl.domain(level, ship);
		SeatSession session = domain.command(player);
		return session != null && CommandPost.handle(level, domain, session, player, payload);
	}

	/** Droit de régler ce bloc, avec les règles du terminal natif. */
	public static boolean mayConfigure(ServerPlayer player, SEBlockEntity block) {
		return block.gridContext() != null && LogicPermissions.mayConfigure(player, block.gridContext(), block.gridPos());
	}
}
