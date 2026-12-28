package fr.spacetractor.client;

import com.spacecraft.client.suit.ClientSuit;
import com.spacecraft.ship.attach.ShipAttachable;
import com.spacecraft.space.EntityGravity;
import fr.spacetractor.TractorBlockEntity;
import fr.spacetractor.TractorPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Le joueur pris dans un rayon : le serveur dit lequel, et sa vitesse est changée ici, juste avant son mouvement, pour rester fluide.
 * Le long du rayon, celui-ci est plus fort que lui ; sur le côté, il s'en échappe en avançant.
 */
final class TractorHold {
	private static final double SPEED = TractorBlockEntity.PLAYER_SPEED;
	private static TractorPayloads.@Nullable Held held;
	private static int left;

	private TractorHold() {
	}

	static void receive(TractorPayloads.Held payload) {
		held = payload;
		left = 5;
	}

	static void tick(Minecraft client) {
		LocalPlayer me = client.player;
		if (held == null || client.isPaused()) {
			return;
		}
		if (me == null || --left < 0 || me.isPassenger() || me.isSpectator() || !me.isAlive()) {
			held = null;
			return;
		}
		Vec3 dir = held.dir(), off = me.getBoundingBox().getCenter().subtract(held.from());
		double along = off.dot(dir);
		Vec3 now = me.getDeltaMovement().subtract(held.frame());
		double speed = held.push() ? along > held.range() - 1 ? 0 : SPEED : -Math.clamp((along - held.stop()) * 0.15, -SPEED, SPEED);
		double forward = now.dot(dir);
		Vec3 side = now.subtract(dir.scale(forward));
		var keys = me.input.keyPresses;
		boolean fights = keys.forward() || keys.backward() || keys.left() || keys.right() || keys.jump() || keys.shift();
		side = fights ? side : side.scale(0.85).subtract(off.subtract(dir.scale(along)).scale(0.012));
		Vec3 next = dir.scale(forward + (speed - forward) * 0.35).add(side).add(held.frame());
		if (!me.getAbilities().flying && !ShipAttachable.isAttached(me) && !ClientSuit.jetpackEngaged(me)) {
			// À pied, le rayon porte aussi son poids : il décolle au lieu de frotter par terre.
			next = next.subtract(EntityGravity.felt(me));
		}
		if (Double.isFinite(next.lengthSqr())) {
			me.setDeltaMovement(next);
			me.resetFallDistance();
		}
	}
}
