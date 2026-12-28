package fr.spacebuilder.client;

import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Les articulations du bras. La cible donne les angles à atteindre (deux segments, un poignet),
 * et le bras les rejoint en douceur : il accélère, dépasse à peine, se recule entre deux blocs.
 */
final class ArmMotion {
	static final float SHOULDER_Y = 9.0F / 16.0F;
	static final float UPPER = 25.0F / 16.0F;
	static final float FORE = 21.0F / 16.0F;
	private static final float TOOL = 11.0F / 16.0F;

	float yaw = 0.6F;
	float upper = 1.95F;
	float fore = -0.6F;
	float wrist = -1.5F;
	float spin;
	float grip = 1.0F;
	/** 0 : bras au repos, 1 : le faisceau est allumé. */
	float beam;
	/** De l'embout du bras à la cible, en blocs. */
	float beamLength;
	private float pull;
	private float yawSpeed;
	private double last = Double.NaN;
	private final Vector3f previous = new Vector3f(Float.NaN);

	/** target : dans le repère du bras (x devant, y en haut), depuis le centre de la tourelle. */
	void update(double time, @Nullable Vector3f target, boolean waiting) {
		float dt = Double.isNaN(last) ? 1.0F : (float) Math.clamp(time - last, 0.0, 0.25);
		if (!Double.isNaN(last) && time < last) {
			dt = 0.0F;
		}
		last = time;
		float t = (float) time;
		float wantYaw, wantUpper, wantFore, wantWrist;
		if (target != null) {
			if (!target.equals(previous, 0.01F)) {
				// Nouveau bloc : l'outil se retire un instant avant de viser.
				pull = Float.isNaN(previous.x) ? 0.0F : 1.0F;
				previous.set(target);
			}
			pull *= (float) Math.exp(-dt * 5.0F);
			float out = (float) Math.hypot(target.x, target.z);
			float up = target.y - SHOULDER_Y;
			float far = Math.max(0.01F, (float) Math.hypot(out, up));
			float reach = Math.clamp(far - TOOL - 0.45F, 1.25F, 2.55F) - pull * 0.55F;
			float r = Math.max(0.75F, out / far * reach);
			float h = up / far * reach;
			if (r < 1.5F) {
				h = Math.max(h, 0.55F);
			}
			h = Math.max(h, -0.35F);
			float c = Math.clamp((float) Math.hypot(r, h), 0.6F, UPPER + FORE - 0.05F);
			float bend = (float) Math.acos(Math.clamp((UPPER * UPPER + c * c - FORE * FORE) / (2.0F * UPPER * c), -1.0F, 1.0F));
			wantUpper = (float) Math.atan2(h, r) + bend;
			float er = UPPER * (float) Math.cos(wantUpper), eh = UPPER * (float) Math.sin(wantUpper);
			wantFore = (float) Math.atan2(h - eh, r - er);
			wantWrist = (float) Math.atan2(up - h, out - r) + (float) Math.sin(t * 9.0F) * 0.03F;
			wantYaw = (float) Math.atan2(-target.z, target.x) + (float) Math.sin(t * 6.3F) * 0.012F;
		} else {
			previous.set(Float.NaN);
			// Au repos : bras replié. S'il attend des pièces, il cherche autour de lui.
			float look = waiting ? (float) Math.sin(t * 0.9F) * 0.9F : (float) Math.sin(t * 0.25F) * 0.12F;
			wantYaw = 0.6F + look;
			wantUpper = 1.95F + (float) Math.sin(t * 0.8F) * 0.02F;
			wantFore = (waiting ? -0.25F : -0.6F) + (float) Math.sin(t * 0.8F + 1.0F) * 0.03F;
			wantWrist = waiting ? -0.9F + (float) Math.sin(t * 1.7F) * 0.25F : -1.5F;
		}
		float ease = 1.0F - (float) Math.exp(-dt * 7.0F);
		float turn = wrap(wantYaw - yaw);
		// La tourelle est lourde : elle prend de l'élan et freine.
		yawSpeed += (turn * 55.0F - yawSpeed * 13.0F) * Math.min(dt, 0.05F);
		yaw = dt >= 0.25F ? wantYaw : wrap(yaw + yawSpeed * dt);
		upper += (wantUpper - upper) * ease;
		fore += wrap(wantFore - fore) * ease;
		wrist = wrap(wrist + wrap(wantWrist - wrist) * ease);
		spin = (spin + dt * (target != null ? 14.0F : 0.6F)) % ((float) Math.PI * 2.0F);
		grip += ((target != null ? 0.25F : 1.0F) - grip) * ease;
		boolean aimed = target != null && Math.abs(turn) < 0.12F && Math.abs(wrap(wantWrist - wrist)) < 0.16F && pull < 0.3F;
		beam += ((aimed ? 1.0F : 0.0F) - beam) * (1.0F - (float) Math.exp(-dt * (aimed ? 12.0F : 25.0F)));
		if (target != null) {
			float tr = UPPER * (float) Math.cos(upper) + FORE * (float) Math.cos(fore) + TOOL * (float) Math.cos(wrist);
			float th = UPPER * (float) Math.sin(upper) + FORE * (float) Math.sin(fore) + TOOL * (float) Math.sin(wrist);
			float out = (float) Math.hypot(target.x, target.z), up = target.y - SHOULDER_Y;
			beamLength = Math.max(0.1F, (float) Math.hypot(out - tr, up - th) - 0.35F);
		}
	}

	static float wrap(float angle) {
		float full = (float) Math.PI * 2.0F;
		angle %= full;
		return angle > Math.PI ? angle - full : angle < -Math.PI ? angle + full : angle;
	}
}
