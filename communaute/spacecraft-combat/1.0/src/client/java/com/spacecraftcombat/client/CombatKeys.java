package com.spacecraftcombat.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.spacecraft.client.ship.PilotView;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.control.ShipPrefs;
import com.spacecraftcombat.data.CombatOptions;
import com.spacecraftcombat.net.CommandPayload.Op;
import com.spacecraftcombat.net.CommandPayload;
import com.spacecraftcombat.net.HudPayload;
import com.spacecraftcombat.weapon.WeaponCore;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** Raccourcis de combat, tous réassignables. La gâchette suit le clic d'attaque, comme les armes natives. */
public final class CombatKeys {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(CombatContent.id("main"));
	public static final KeyMapping TERMINAL = key("terminal", GLFW.GLFW_KEY_M);
	private static final KeyMapping FIRE = key("fire", GLFW.GLFW_KEY_UNKNOWN);
	private static final KeyMapping DESIGNATE = key("designate", GLFW.GLFW_KEY_V);
	private static final KeyMapping RELEASE = key("release", GLFW.GLFW_KEY_H);
	private static final KeyMapping NEXT = key("weapon_next", GLFW.GLFW_KEY_GRAVE_ACCENT);
	private static final KeyMapping TRACK = key("track_next", GLFW.GLFW_KEY_KP_ADD);
	private static final KeyMapping AXES = key("axes", GLFW.GLFW_KEY_U);
	private static final KeyMapping MARKERS = key("markers", GLFW.GLFW_KEY_Y);
	private static final KeyMapping PROFILE = key("profile_next", GLFW.GLFW_KEY_KP_MULTIPLY);
	private static final KeyMapping FORCE = key("force", GLFW.GLFW_KEY_KP_0);
	private static final KeyMapping[] GROUPS = new KeyMapping[WeaponCore.GROUPS];
	private static final KeyMapping[] PROFILES = new KeyMapping[CombatOptions.PROFILES.size()];
	private static final int HEARTBEAT = 2;
	private static boolean firing;
	private static boolean forcing;

	static {
		for (int i = 0; i < GROUPS.length; i++) {
			GROUPS[i] = key("group_" + (i + 1), GLFW.GLFW_KEY_KP_1 + i);
		}
		for (int i = 0; i < PROFILES.length; i++) {
			PROFILES[i] = key("profile_" + CombatOptions.PROFILES.get(i), GLFW.GLFW_KEY_UNKNOWN);
		}
	}

	private CombatKeys() {
	}

	private static KeyMapping key(String name, int code) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.spacecraft_combat." + name, InputConstants.Type.KEYSYM, code, CATEGORY));
	}

	static void initialize() {
	}

	/** Avant les commandes vanilla : la gâchette ne casse pas de bloc. */
	static void before(Minecraft minecraft) {
		if (armed() && minecraft.gui.screen() == null) {
			while (minecraft.options.keyAttack.consumeClick()) {
				// Lu en continu par after().
			}
		}
	}

	/** Le joueur commande un vaisseau dont au moins un groupe actif contient une arme. */
	private static boolean armed() {
		HudPayload hud = CombatClientState.hud();
		return CombatClientState.seated() && PilotView.isCommanding()
			&& hud.arms().stream().anyMatch(arm -> (arm.groups() & hud.groups().active()) != 0);
	}

	static void after(Minecraft minecraft) {
		if (minecraft.player == null || minecraft.level == null) {
			firing = forcing = false;
			return;
		}
		boolean free = minecraft.gui.screen() == null;
		long now = minecraft.level.getGameTime();
		boolean fire = free && armed() && (minecraft.options.keyAttack.isDown() || FIRE.isDown());
		if (fire && (!firing || now % HEARTBEAT == 0) || !fire && firing) {
			CombatClientState.send(Op.TRIGGER, fire ? 1 : 0, 0);
		}
		firing = fire;
		boolean force = free && CombatClientState.seated() && FORCE.isDown();
		if (force && (!forcing || now % HEARTBEAT == 0) || !force && forcing) {
			CombatClientState.send(Op.FORCE, force ? 1 : 0, 0);
		}
		forcing = force;
		if (!CombatClientState.seated()) {
			while (TERMINAL.consumeClick()) {
				minecraft.player.sendOverlayMessage(Component.translatable("message.spacecraft_combat.no_station"));
			}
			drain();
			return;
		}
		HudPayload hud = CombatClientState.hud();
		while (TERMINAL.consumeClick()) {
			minecraft.gui.setScreen(new CombatScreen());
		}
		while (DESIGNATE.consumeClick()) {
			designate(minecraft, hud);
		}
		while (RELEASE.consumeClick()) {
			CombatClientState.send(Op.RELEASE, 0, 0);
		}
		while (NEXT.consumeClick()) {
			CombatClientState.send(Op.GROUP_NEXT, 0, 0);
		}
		while (TRACK.consumeClick()) {
			CombatClientState.send(Op.TRACK, nextTracked(hud), 0);
		}
		while (AXES.consumeClick()) {
			boolean on = (hud.groups().flags() & ShipPrefs.AXES) == 0;
			CombatClientState.send(Op.FLAG, ShipPrefs.AXES, 0);
			minecraft.player.sendOverlayMessage(Component.translatable("message.spacecraft_combat.axes." + (on ? "on" : "off")));
		}
		while (MARKERS.consumeClick()) {
			markers(minecraft, hud);
		}
		while (PROFILE.consumeClick()) {
			profile(minecraft, hud, (hud.power().profile() + 1) % CombatOptions.PROFILES.size());
		}
		for (int i = 0; i < PROFILES.length; i++) {
			while (PROFILES[i].consumeClick()) {
				profile(minecraft, hud, i);
			}
		}
		for (int i = 0; i < GROUPS.length; i++) {
			while (GROUPS[i].consumeClick()) {
				CombatClientState.send(Op.GROUP_TOGGLE, i, 0);
			}
		}
	}

	/** Bascule les points d'avance ; s'il manque quelque chose pour les voir, les laisse allumés et dit quoi. */
	private static void markers(Minecraft minecraft, HudPayload hud) {
		boolean shown = (hud.groups().flags() & ShipPrefs.MARKERS) != 0;
		String missing = hud.computer() < 0 ? "no_computer" : hud.computer() == 0 ? "markers.basic" : hud.target() == null ? "markers.no_target" : null;
		if (!shown || missing == null) {
			CombatClientState.send(Op.FLAG, ShipPrefs.MARKERS, 0);
		}
		minecraft.player.sendOverlayMessage(missing == null ? Component.translatable("message.spacecraft_combat.markers." + (shown ? "off" : "on"))
			: Component.translatable("message.spacecraft_combat." + missing, DESIGNATE.getTranslatedKeyMessage()));
	}

	private static void profile(Minecraft minecraft, HudPayload hud, int profile) {
		if (hud.power().profile() < 0) {
			minecraft.player.sendOverlayMessage(Component.translatable("message.spacecraft_combat.no_distributor"));
			return;
		}
		CombatClientState.send(Op.PROFILE, profile, 0);
	}

	/** Groupe suivi suivant, parmi ceux qui ont une arme. */
	private static int nextTracked(HudPayload hud) {
		int tracked = hud.groups().tracked();
		for (int step = 1; step <= WeaponCore.GROUPS; step++) {
			int group = (tracked + step) % WeaponCore.GROUPS;
			if (hud.arms().stream().anyMatch(arm -> (arm.groups() & 1 << group) != 0)) {
				return group;
			}
		}
		return (tracked + 1) % WeaponCore.GROUPS;
	}

	private static void designate(Minecraft minecraft, HudPayload hud) {
		if (hud.computer() < 0) {
			minecraft.player.sendOverlayMessage(Component.translatable("message.spacecraft_combat.no_computer"));
			return;
		}
		Camera camera = minecraft.gameRenderer.mainCamera();
		var forward = camera.forwardVector();
		CombatClientState.send(new CommandPayload(Op.DESIGNATE, 0, 0, 0, camera.position(), new Vec3(forward.x(), forward.y(), forward.z()).normalize(), ""));
	}

	private static void drain() {
		for (KeyMapping[] keys : new KeyMapping[][] {GROUPS, PROFILES, {DESIGNATE, RELEASE, NEXT, TRACK, AXES, MARKERS, PROFILE}}) {
			for (KeyMapping key : keys) {
				while (key.consumeClick()) {
					// Appuis faits hors d'un poste : oubliés.
				}
			}
		}
	}
}
