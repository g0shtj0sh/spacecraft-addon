package com.spacecraftcombat.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraftcombat.content.CombatContent;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Explosion d'un missile, d'une torpille ou d'un obus d'artillerie, sur le rayon réel des dégâts. Tout se déduit de l'âge et d'une graine.
 * Le repère local a son axe Z vers l'extérieur de la coque.
 */
final class Blast {
	static final Identifier TEXTURE = CombatContent.id("textures/projectile/explosion.png");
	private static final int FULL_LIGHT = 0xF000F0;
	private static final int FRAMES = 16;
	/** Une ligne de 32 pixels par image, plus celle des débris. */
	private static final float ROWS = FRAMES + 1;
	private static final int SIDES = 8;
	private static final int RANKS = 5;
	private static final float[][][] LUMPS = lumps();
	private static final int[][] BOX = {{0, 2, 3, 1}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 3, 7, 5}, {2, 6, 7, 3}, {0, 1, 5, 4}};

	/** Durée en secondes, nombre de boules, de débris et d'anneaux, couleur de l'onde. */
	private record Kind(double seconds, int balls, int debris, int rings, int color) {
	}

	private static final Map<String, Kind> KINDS = Map.of(
		"light_missile", new Kind(0.8, 7, 6, 1, 0xFFC46E),
		"artillery", new Kind(0.95, 9, 8, 1, 0xFFBA64),
		"standard_missile", new Kind(1.1, 11, 10, 1, 0xFFB05A),
		"heavy_missile", new Kind(1.5, 16, 16, 2, 0xFF963C),
		"torpedo", new Kind(2.1, 22, 22, 3, 0xFF6E3C));

	private record Ball(Vector3f way, float far, float born, float size, float life, float spin, float[][] shape) {
	}

	private record Bit(Vector3f way, float speed, float size, float life, float spin) {
	}

	private final Kind kind;
	private final float radius;
	final double birth;
	/** Position monde, ou dans la grille du vaisseau touché si {@code ship} est positif. */
	final Vec3 at;
	final int ship;
	private final Quaternionf turn;
	private final Ball[] balls;
	private final Bit[] bits;

	private Blast(Kind kind, double radius, double birth, Vec3 at, int ship, Vec3 out, long seed) {
		this.kind = kind;
		this.radius = (float) radius;
		this.birth = birth;
		this.at = at;
		this.ship = ship;
		turn = new Quaternionf().rotationTo(0, 0, 1, (float) out.x, (float) out.y, (float) out.z);
		Random random = new Random(seed * 0x9E3779B97F4A7C15L);
		balls = new Ball[kind.balls()];
		for (int i = 0; i < balls.length; i++) {
			double angle = 2 * Math.PI * (i * 0.618 + random.nextDouble() * 0.12);
			double z = 1.35 * (i + 0.5) / balls.length;
			double flat = Math.sqrt(Math.max(0, 1 - (1 - z) * (1 - z)));
			balls[i] = new Ball(new Vector3f((float) (flat * Math.cos(angle)), (float) (flat * Math.sin(angle)), (float) (1 - z)),
				i == 0 ? 0 : between(random, 0.45, 1), i == 0 ? 0 : between(random, 0, 0.1), this.radius * (i == 0 ? 0.62F : between(random, 0.3, 0.46)),
				between(random, 0.74, 0.95), between(random, -0.9, 0.9), LUMPS[random.nextInt(LUMPS.length)]);
		}
		bits = new Bit[kind.debris()];
		for (int i = 0; i < bits.length; i++) {
			double angle = 2 * Math.PI * random.nextDouble();
			double z = between(random, 0.05, 1);
			double flat = Math.sqrt(1 - z * z);
			bits[i] = new Bit(new Vector3f((float) (flat * Math.cos(angle)), (float) (flat * Math.sin(angle)), (float) z), this.radius * between(random, 1.1, 1.9),
				this.radius * between(random, 0.035, 0.075), between(random, 0.45, 0.95), between(random, 5, 16));
		}
	}

	/** Vide si cette arme n'a pas d'explosion propre. {@code out} : direction de sortie, unitaire. */
	static @Nullable Blast of(String weapon, double radius, double birth, Vec3 at, int ship, Vec3 out, long seed) {
		Kind kind = KINDS.get(weapon);
		return kind == null || radius <= 0 ? null : new Blast(kind, radius, birth, at, ship, out, seed);
	}

	private static float between(Random random, double low, double high) {
		return (float) (low + (high - low) * random.nextDouble());
	}

	/** De 0 à 1, vite puis lentement. */
	private static float ease(double x) {
		double left = 1 - Math.clamp(x, 0, 1);
		return (float) (1 - left * left * left);
	}

	/** Boules cabossées de rayon 1 : faces de 20 nombres tournées vers l'extérieur. */
	private static float[][][] lumps() {
		float[][][] lumps = new float[4][][];
		for (int s = 0; s < lumps.length; s++) {
			Random random = new Random(s + 1);
			Vector3f[][] points = new Vector3f[RANKS + 1][SIDES];
			for (int j = 0; j <= RANKS; j++) {
				for (int i = 0; i < SIDES; i++) {
					double fall = Math.PI * j / RANKS;
					double angle = 2 * Math.PI * i / SIDES;
					points[j][i] = i > 0 && (j == 0 || j == RANKS) ? points[j][0]
						: new Vector3f((float) (Math.sin(fall) * Math.sin(angle)), (float) Math.cos(fall), (float) (Math.sin(fall) * Math.cos(angle)))
							.mul(1 + 0.32F * (random.nextFloat() - 0.6F));
				}
			}
			lumps[s] = new float[RANKS * SIDES][];
			for (int j = 0; j < RANKS; j++) {
				for (int i = 0; i < SIDES; i++) {
					// Haut gauche, bas gauche, bas droite, haut droite : sens direct vu de l'extérieur.
					Vector3f[] p = {points[j][i], points[j + 1][i], points[j + 1][(i + 1) % SIDES], points[j][(i + 1) % SIDES]};
					float[] quad = new float[20];
					for (int v = 0; v < 4; v++) {
						quad[v * 5] = p[v].x;
						quad[v * 5 + 1] = p[v].y;
						quad[v * 5 + 2] = p[v].z;
						quad[v * 5 + 3] = (i + (v > 1 ? 1 : 0)) / (float) SIDES;
						quad[v * 5 + 4] = (j + (v == 1 || v == 2 ? 1 : 0)) / (float) RANKS;
					}
					lumps[s][j * SIDES + i] = quad;
				}
			}
		}
		return lumps;
	}

	boolean over(double now) {
		return now - birth > kind.seconds() * 20 || birth > now + 20;
	}

	private double age(double now) {
		return Math.max(0, now - birth) / 20 / kind.seconds();
	}

	private Vec3 world(Vec3 center, Vector3f local) {
		Vector3f p = turn.transform(new Vector3f(local));
		return center.add(p.x, p.y, p.z);
	}

	/** Lumière : éclair, lueur, ondes et traînées. {@code center} en coordonnées du monde. */
	void light(ShotRenderer.Paint paint, Vec3 center, double now) {
		double age = age(now);
		double seconds = age * kind.seconds();
		Vec3 heart = world(center, new Vector3f(0, 0, radius * 0.25F));
		// Au loin, seule la lumière garde une taille minimale : la boule de feu reste à la vraie taille des dégâts.
		double wide = Math.max(1, paint.blocks(heart, 15) / radius);
		double pull = radius * 1.2;
		// Du fond vers l'avant, à des distances différentes : ces disques écrivent la profondeur et se hacheraient dans un même plan.
		if (age < 0.6) {
			paint.glow(heart, pull, 0, radius * 1.9 * wide, ShotRenderer.alpha(0xFF8228, 0.5 * Math.pow(1 - age / 0.6, 1.5)), ShotRenderer.alpha(0xFF8228, 0));
		}
		if (seconds < 0.1) {
			double k = 1 - seconds / 0.1;
			paint.glow(heart, pull * 1.1, 0, radius * 1.7 * wide, ShotRenderer.alpha(0xFFE2AA, 0.75 * k), ShotRenderer.alpha(0xFFE2AA, 0));
			paint.glow(heart, pull * 1.2, 0, radius * 0.95 * wide, ShotRenderer.alpha(0xFFFFFF, k), ShotRenderer.alpha(0xFFFFFF, 0));
		}
		for (int i = 0; i < kind.rings(); i++) {
			double u = (age - 0.02 - 0.05 * i) / 0.42;
			if (u < 0 || u >= 1) {
				continue;
			}
			float outer = (float) (radius * (0.3 + (1.5 - 0.15 * i) * ease(u)));
			float width = (float) (radius * 0.2 * (1 - u * 0.6));
			int color = ShotRenderer.alpha(kind.color(), 0.85 * Math.pow(1 - u, 1.2));
			Quaternionf tilt = new Quaternionf();
			if (i == 1) {
				tilt.rotateX((float) Math.toRadians(62));
			} else if (i == 2) {
				tilt.rotateY((float) Math.toRadians(62));
			}
			int sides = 24;
			for (int j = 0; j < sides; j++) {
				Vector3f a = spoke(tilt, j, sides);
				Vector3f b = spoke(tilt, j + 1, sides);
				paint.quad(ring(center, a, outer - width), ring(center, b, outer - width), ring(center, b, outer), ring(center, a, outer), color & 0xFFFFFF, color);
				paint.quad(ring(center, a, outer), ring(center, b, outer), ring(center, b, outer + width / 4), ring(center, a, outer + width / 4), color, color & 0xFFFFFF);
			}
		}
		for (Bit bit : bits) {
			double u = age / bit.life();
			if (u < 1) {
				double before = 1 - Math.max(0, u - 0.16);
				paint.line(world(center, new Vector3f(bit.way()).mul((float) (bit.speed() * (1 - before * before)))), world(center, place(bit, u)), bit.size() * 0.6,
					ShotRenderer.alpha(0xFF9632, 0), ShotRenderer.alpha(0xFF9632, 0.9 * (1 - u)));
			}
		}
	}

	private static Vector3f spoke(Quaternionf tilt, int i, int sides) {
		double angle = 2 * Math.PI * i / sides;
		return tilt.transform(new Vector3f((float) Math.cos(angle), (float) Math.sin(angle), 0));
	}

	private Vec3 ring(Vec3 center, Vector3f way, float distance) {
		// Un peu décollé de la coque, qui sinon mangerait la moitié de l'onde.
		return world(center, new Vector3f(way).mul(distance).add(0, 0, 0.12F));
	}

	private static Vector3f place(Bit bit, double u) {
		return new Vector3f(bit.way()).mul((float) (bit.speed() * (1 - (1 - u) * (1 - u))));
	}

	/** Boule de feu, fumée et débris. {@code center} relatif à la caméra. */
	void solid(PoseStack.Pose pose, VertexConsumer buffer, Vector3f center, double now) {
		double age = age(now);
		Vector3f[] p = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
		for (int i = 0; i < balls.length; i++) {
			Ball ball = balls[i];
			float u = (float) ((age - ball.born()) / ball.life());
			if (u < 0 || u >= 1) {
				continue;
			}
			float size = ball.size() * (0.35F + 0.65F * ease(u * 4)) * (1 + 0.12F * Math.max(0, u - 0.5F) / 0.5F);
			Vector3f middle = turn.transform(new Vector3f(ball.way()).mul(radius * (0.12F + 0.56F * ball.far() * ease(u * 2.6) + 0.1F * ball.far() * u))).add(center);
			Quaternionf roll = new Quaternionf(turn).rotateX(i * 0.82F + ball.spin() * u).rotateY(i * 1.45F + ball.spin() * u);
			int frame = Math.min(FRAMES - 1, (int) (u * FRAMES));
			float hot = Math.max(0, 1 - u * 2.2F);
			for (float[] q : ball.shape()) {
				for (int v = 0; v < 4; v++) {
					roll.transform(p[v].set(q[v * 5], q[v * 5 + 1], q[v * 5 + 2])).mul(size).add(middle);
				}
				int gray = gray(hot + (1 - hot) * shade(p));
				for (int v = 0; v < 4; v++) {
					vertex(pose, buffer, p[v], gray, q[v * 5 + 3], (frame + q[v * 5 + 4]) / ROWS);
				}
			}
		}
		for (int i = 0; i < bits.length; i++) {
			Bit bit = bits[i];
			float u = (float) (age / bit.life());
			if (u >= 1) {
				continue;
			}
			Vector3f middle = turn.transform(place(bit, u)).add(center);
			Quaternionf roll = new Quaternionf(turn).rotateX(bit.spin() * u).rotateY(bit.spin() * 0.7F * u);
			float size = bit.size() * (1 - 0.6F * u);
			for (int[] face : BOX) {
				for (int v = 0; v < 4; v++) {
					int c = face[v];
					roll.transform(p[v].set((c & 1) == 0 ? -1 : 1, (c & 2) == 0 ? -0.6F : 0.6F, (c & 4) == 0 ? -1.7F : 1.7F)).mul(size).add(middle);
				}
				int gray = gray(shade(p));
				for (int v = 0; v < 4; v++) {
					vertex(pose, buffer, p[v], gray, (i % 4 + (v == 1 || v == 2 ? 1 : 0)) / 8F, (FRAMES + (v > 1 ? 0.25F : 0)) / ROWS);
				}
			}
		}
	}

	private static float shade(Vector3f[] p) {
		Vector3f n = new Vector3f(p[2]).sub(p[0]).cross(new Vector3f(p[3]).sub(p[1]));
		return n.lengthSquared() < 1e-12F ? 1 : 0.72F + 0.36F * Math.abs(n.normalize().dot(-0.45F, 0.8F, -0.4F));
	}

	private static int gray(float light) {
		int g = Math.round(255 * Math.clamp(light, 0, 1));
		return 0xFF000000 | g << 16 | g << 8 | g;
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vector3f p, int color, float u, float v) {
		buffer.addVertex(pose, p.x, p.y, p.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_LIGHT).setNormal(0, 1, 0);
	}

	static List<String> weapons() {
		return List.copyOf(KINDS.keySet());
	}
}
