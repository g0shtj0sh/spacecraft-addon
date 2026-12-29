package com.spacecraftcombat.client;

import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.data.WeaponDef;
import com.spacecraftcombat.net.CommandPayload;
import com.spacecraftcombat.net.DamagePayload;
import com.spacecraftcombat.net.HudPayload;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Dernier état reçu du serveur. Vide hors d'un poste autorisé. */
public final class CombatClientState {
	/** Distances de lecture manuelle des axes, sans ordinateur. */
	public static final int[] AXIS_DISTANCES = {50, 100, 200, 300, 400, 600, 800};
	private static final HudPayload.Groups NO_GROUPS = HudPayload.EMPTY.groups();
	private static HudPayload hud = HudPayload.EMPTY;
	private static DamagePayload damage = new DamagePayload(List.of(), List.of());
	private static int axisDistance = 2;
	private static net.minecraft.core.BlockPos located;

	private CombatClientState() {
	}

	static void accept(HudPayload payload) {
		hud = payload;
		if (!payload.seated()) {
			damage = new DamagePayload(List.of(), List.of());
			located = null;
		}
	}

	static void accept(DamagePayload payload) {
		damage = payload;
	}

	public static HudPayload hud() {
		return hud;
	}

	public static DamagePayload damage() {
		return damage;
	}

	public static boolean seated() {
		return hud.seated() && hud.groups() != NO_GROUPS;
	}

	/** Module à localiser depuis la vue d'avaries, en coordonnées du vaisseau commandé. */
	public static net.minecraft.core.BlockPos located() {
		return located;
	}

	public static void locate(net.minecraft.core.BlockPos pos) {
		located = pos != null && pos.equals(located) ? null : pos;
	}

	public static int axisDistance() {
		return AXIS_DISTANCES[axisDistance];
	}

	public static void nextAxisDistance() {
		axisDistance = (axisDistance + 1) % AXIS_DISTANCES.length;
	}

	public static WeaponDef def(int weapon) {
		return CombatConfig.catalog().weapon(Catalog.WEAPON_IDS.get(Math.clamp(weapon, 0, Catalog.WEAPON_IDS.size() - 1)));
	}

	public static Component shortName(int weapon) {
		return Component.translatable("gui.spacecraft_combat.short." + def(weapon).id());
	}

	public static Component groupName(int group) {
		String name = hud.groups().names().get(group);
		return name.isBlank() ? Component.translatable("gui.spacecraft_combat.group." + (group + 1)) : Component.literal(name);
	}

	public static void send(CommandPayload payload) {
		if (ClientPlayNetworking.canSend(CommandPayload.TYPE)) {
			ClientPlayNetworking.send(payload);
		}
	}

	public static void send(CommandPayload.Op op, int a, int b) {
		send(CommandPayload.of(op, a, b));
	}

	public static void send(CommandPayload.Op op, int a, long id, String text) {
		send(new CommandPayload(op, a, 0, id, Vec3.ZERO, Vec3.ZERO, text));
	}
}
