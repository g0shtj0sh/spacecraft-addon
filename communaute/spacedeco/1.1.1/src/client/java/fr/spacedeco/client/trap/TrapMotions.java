package fr.spacedeco.client.trap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.paint.ClientWorldPaint;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.content.block.multicell.Footprint;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import com.spacecraft.paint.PaintFinish;
import fr.spacedeco.SpaceDeco;
import fr.spacedeco.trap.TrapBlock;
import fr.spacedeco.trap.TrapMotion;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/** Les trappes qui bougent en ce moment. Une fois arrêtées, elles sont oubliées : il ne reste que le bloc, sans aucun calcul. */
final class TrapMotions {
	private static final double SEE_DISTANCE = 96.0;
	/** Le bloc fermé met un instant à revenir à l'écran : on garde ses panneaux jusque-là. */
	private static final int HOLD_TICKS = 6;

	private record Key(int ship, BlockPos pos) {
	}

	private record Motion(boolean open, int step, long start) {
	}

	private static final Map<Key, Motion> MOTIONS = new HashMap<>();
	private static @Nullable ClientLevel known;
	/** L'avancée dans le tick de l'image en cours, la même que celle des vaisseaux. */
	static float partial;

	private TrapMotions() {
	}

	static void receive(TrapMotion motion) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		follow(level);
		MOTIONS.put(new Key(motion.ship(), motion.pos()), new Motion(motion.open(), motion.step(), level.getGameTime()));
	}

	private static void follow(@Nullable ClientLevel level) {
		if (known != level) {
			known = level;
			MOTIONS.clear();
		}
	}

	static int moving() {
		return MOTIONS.size();
	}

	static void collect(LevelRenderContext context) {
		if (MOTIONS.isEmpty()) {
			return;
		}
		ClientLevel level = Minecraft.getInstance().level;
		follow(level);
		if (level == null) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		for (Iterator<Map.Entry<Key, Motion>> each = MOTIONS.entrySet().iterator(); each.hasNext();) {
			Map.Entry<Key, Motion> entry = each.next();
			Key key = entry.getKey();
			Motion motion = entry.getValue();
			ShipEntity ship = key.ship < 0 ? null : level.getEntity(key.ship) instanceof ShipEntity found ? found : null;
			BlockState state = key.ship < 0 ? level.getBlockState(key.pos) : ship == null ? null : ship.getBlockState(key.pos);
			if (state == null || !(state.getBlock() instanceof TrapBlock block) || !block.isMain(state)) {
				each.remove();
				continue;
			}
			double passed = level.getGameTime() - motion.start + partial;
			double step = motion.step + (motion.open ? passed : -passed);
			if (motion.open ? step >= block.steps() : step < -HOLD_TICKS) {
				each.remove();
				continue;
			}
			List<List<TrapMesh.Face>> images = TrapMesh.of(block).images;
			if (!images.isEmpty()) {
				int image = Math.clamp((int) (step * images.size() / block.steps()), 0, images.size() - 1);
				draw(context, level, block, state, key.pos, ship, images.get(image), camera);
			}
		}
	}

	private static void draw(LevelRenderContext context, ClientLevel level, TrapBlock block, BlockState state, BlockPos pos, @Nullable ShipEntity ship,
		List<TrapMesh.Face> faces, Vec3 camera) {
		ShipTransform pose = ship == null ? null : ship.getClientExtension() instanceof ClientShipState there ? there.renderTransform(partial) : ship.getTransform();
		Vec3 center = FootprintBlock.center(state, pos), middle = pose == null ? center : pose.toWorld(center);
		if (middle.distanceToSqr(camera) > SEE_DISTANCE * SEE_DISTANCE) {
			return;
		}
		// Les trois axes de la trappe dans le monde : une face du dessin s'y pose sans autre calcul.
		Vec3[] axis = new Vec3[3];
		for (int i = 0; i < 3; i++) {
			Vector3d unit = FootprintBlock.orientation(state).rotation().transform(i == 0 ? 1 : 0, i == 1 ? 1 : 0, i == 2 ? 1 : 0, new Vector3d());
			Vec3 turned = new Vec3(unit.x, unit.y, unit.z);
			axis[i] = pose == null ? turned : pose.toWorldDir(turned);
		}
		Footprint footprint = block.spec().footprint();
		int light = 0;
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (double side = -0.8; side <= 0.8; side += 0.8) {
			Vec3 near = middle.add(axis[1].scale(side));
			light = LightCoordsUtil.max(light, LightCoordsUtil.getLightCoords(level, at.set(near.x, near.y, near.z)));
		}
		int paint = ship == null ? ClientWorldPaint.get(pos) : ship.getStorage().getPaint(pos);
		int[] tints = new int[TrapTints.COUNT];
		for (int matter = 0; matter < tints.length; matter++) {
			tints[matter] = TrapTints.tint(state, matter, paint);
		}
		double half = footprint.sizeX() / 2.0;
		Panels panels = new Panels(faces, middle.subtract(camera), axis, half, light, tints, TrapSkins.finish(state, paint));
		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.cutoutMovingBlock(), panels::emit);
		if (block.style.glazed()) {
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.translucentMovingBlock(), panels::glass);
		}
	}

	/** Les panneaux d'une image, posés dans le monde. */
	private record Panels(List<TrapMesh.Face> faces, Vec3 from, Vec3[] axis, double half, int light, int[] tints, PaintFinish finish) {
		void emit(PoseStack.Pose pose, VertexConsumer out) {
			TextureAtlasSprite plain = sprite(SpaceDeco.id("block/trap/plain")), shaft = sprite(SpaceDeco.id("block/trap/shaft"));
			TextureAtlasSprite[] base = new TextureAtlasSprite[16], over = new TextureAtlasSprite[16];
			float[] shade = shades();
			for (TrapMesh.Face face : faces) {
				if (face.matter() == TrapMesh.GLASS) {
					continue;
				}
				float bright = shade[side(face.at())];
				TrapMesh.Skin skin = finish == PaintFinish.STANDARD ? null : face.skin();
				if (skin != null) {
					int free = skin.free(), glow = finish.emission();
					if (base[free] == null) {
						base[free] = sprite(TrapSkins.base(finish, free));
						Identifier shine = TrapSkins.over(finish, free);
						over[free] = shine == null ? null : sprite(shine);
					}
					put(pose, out, face, base[free], skin.uv(), tints[TrapTints.FINISH], glow > 0 ? 1 : bright, glow);
					if (over[free] != null) {
						put(pose, out, face, over[free], skin.uv(), -1, glow > 0 ? 1 : bright, glow);
					}
					continue;
				}
				boolean lit = face.matter() == TrapMesh.GLOW || face.matter() == TrapMesh.LAMP;
				if (face.sprite() == TrapMesh.SHAFT) {
					put(pose, out, face, shaft, face.uv(), -1, bright, 0);
				} else {
					put(pose, out, face, plain, null, ARGB.multiply(0xFF000000 | face.color(), tints[face.matter()]), lit ? 1 : bright, lit ? 13 : 0);
				}
			}
		}

		/** Les vitres, à part : elles se mélangent à ce qu'il y a derrière. */
		void glass(PoseStack.Pose pose, VertexConsumer out) {
			TextureAtlasSprite plain = sprite(SpaceDeco.id("block/trap/plain"));
			float[] shade = shades();
			for (TrapMesh.Face face : faces) {
				if (face.matter() == TrapMesh.GLASS) {
					// Les trois verres du dessin : le fond, un reflet, l'éclat.
					int green = ARGB.green(face.color()), alpha = green > 235 ? 150 : green > 195 ? 92 : 58;
					put(pose, out, face, plain, null, ARGB.color(alpha, face.color()), shade[side(face.at())], 0);
				}
			}
		}

		private void put(PoseStack.Pose pose, VertexConsumer out, TrapMesh.Face face, TextureAtlasSprite sprite, float @Nullable [] uv, int color,
			float bright, int emission) {
			float[] at = face.at();
			int shaded = ARGB.color(ARGB.alpha(color), (int) (ARGB.red(color) * bright), (int) (ARGB.green(color) * bright), (int) (ARGB.blue(color) * bright));
			int lit = emission == 0 ? light : LightCoordsUtil.lightCoordsWithEmission(light, emission);
			for (int i = 0; i < 4; i++) {
				// Un rien plus mince que le bloc : fermé, c'est lui qu'on voit.
				double x = at[i * 3] / TrapMesh.P - half, y = (at[i * 3 + 1] / TrapMesh.P - 0.5) * 0.998, z = at[i * 3 + 2] / TrapMesh.P - half;
				out.addVertex(pose, (float) (from.x + axis[0].x * x + axis[1].x * y + axis[2].x * z),
						(float) (from.y + axis[0].y * x + axis[1].y * y + axis[2].y * z), (float) (from.z + axis[0].z * x + axis[1].z * y + axis[2].z * z))
					.setColor(shaded)
					.setUv(sprite.getU(uv == null ? 0.5F : uv[i * 2]), sprite.getV(uv == null ? 0.5F : uv[i * 2 + 1]))
					.setLight(lit)
					.setNormal(pose, 0, 1, 0);
			}
		}

		private float[] shades() {
			float[] shade = new float[6];
			for (int i = 0; i < 3; i++) {
				shade[i * 2] = shade(axis[i]);
				shade[i * 2 + 1] = shade(axis[i].scale(-1));
			}
			return shade;
		}

		private static TextureAtlasSprite sprite(Identifier texture) {
			return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(texture);
		}

		/** L'axe vers lequel regarde une face, dans l'ordre +x, -x, +y, -y, +z, -z. */
		private static int side(float[] at) {
			float ax = at[3] - at[0], ay = at[4] - at[1], az = at[5] - at[2], bx = at[6] - at[3], by = at[7] - at[4], bz = at[8] - at[5];
			float x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx;
			float ux = Math.abs(x), uy = Math.abs(y), uz = Math.abs(z);
			return uy >= ux && uy >= uz ? y > 0 ? 2 : 3 : ux > uz ? x > 0 ? 0 : 1 : z > 0 ? 4 : 5;
		}

		/** La même ombre que les blocs, même quand un vaisseau penche. */
		private static float shade(Vec3 normal) {
			double top = normal.y > 0 ? 1.0 : 0.5;
			return (float) Math.min(1, normal.x * normal.x * 0.6 + normal.y * normal.y * top + normal.z * normal.z * 0.8);
		}
	}
}
