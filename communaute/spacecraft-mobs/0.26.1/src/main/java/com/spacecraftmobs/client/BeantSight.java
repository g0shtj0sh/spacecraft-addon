package com.spacecraftmobs.client;

import com.spacecraftmobs.Beant;
import com.spacecraftmobs.compat.Hulls;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Le Béant est-il à l'écran ? Jugé avec la vraie caméra : à pied, au poste de pilotage ou en vue extérieure. */
final class BeantSight {
	private BeantSight() {}

	static boolean visible(Beant beant) {
		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft.player == null || minecraft.player.isSpectator())
			return false;

		Camera camera = minecraft.gameRenderer.mainCamera();
		Vec3 eye = camera.position(), head = beant.gaze(), way = head.subtract(eye);
		double distance = way.length();

		if (way.horizontalDistance() > minecraft.options.getEffectiveRenderDistance() * 16 * 0.95)
			return false;

		Vector3f forward = new Vector3f(camera.forwardVector());

		if (way.dot(new Vec3(forward.x, forward.y, forward.z)) < distance * Math.cos(Math.toRadians(camera.getFov() / 2)))
			return false;

		// Le centre de la tête ou un de ses côtés, par une vitre ou à ciel ouvert.
		Vec3 side = way.cross(new Vec3(0, 1, 0)).normalize().scale(2.5 * beant.getScale()), up = new Vec3(0, 2.5 * beant.getScale(), 0);

		for (Vec3 point : new Vec3[] {head, head.add(side), head.subtract(side), head.add(up), head.subtract(up)})
			if (Hulls.seesOut(beant.level(), eye, point) && Hulls.openSpace(beant.level(), eye, point))
				return true;

		return false;
	}
}
