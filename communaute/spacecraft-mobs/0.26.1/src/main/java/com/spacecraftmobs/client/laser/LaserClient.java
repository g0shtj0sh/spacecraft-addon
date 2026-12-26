package com.spacecraftmobs.client.laser;

import com.geckolib.animatable.client.GeoRenderProvider;
import com.geckolib.renderer.GeoItemRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.spacecraftmobs.LaserRifle;
import com.spacecraftmobs.SpaceCraftMobs;
import com.spacecraftmobs.client.laser.LaserAnim.Bone;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Fusil laser vu par le joueur : touches, poses en 1re et 3e personne, traits d'énergie. */
public final class LaserClient {
	/** Ce que fait un porteur du fusil. Les temps sont en secondes de jeu. */
	static final class Holder {
		private @Nullable String act;
		private double start, blend = -9;
		private Map<String, Bone> gun = Map.of(), body = Map.of(), oldGun = Map.of(), oldBody = Map.of();
		private String mode = "tenue";
		private float aim, aimO, run, runO, walk, walkO, still, stillO;
		/** Bouche du canon à la dernière image, dans le monde. */
		private @Nullable Vec3 muzzle;

		void begin(@Nullable String act, double now) {
			this.oldGun = this.gun;
			this.oldBody = this.body;
			this.blend = now;
			this.act = act;
			this.start = now;
		}

		boolean busy(String... acts) {
			return this.act != null && List.of(acts).contains(this.act);
		}
	}

	/** Pose d'un porteur, prête pour le modèle du joueur. */
	public record Stance(Map<String, Bone> body, float follow) {}

	/** Trait en vol, tel qu'il est dessiné : il sort du canon puis rejoint la ligne de visée. */
	private static final class Bolt {
		private final @Nullable Holder holder;
		private final Vec3 from, way;
		private final double speed, born;
		/** Écart entre la bouche du canon et la ligne de visée, et avance du canon sur l'œil ; connus à la première image. */
		private @Nullable Vec3 offset;
		private double start, end = Double.MAX_VALUE;

		Bolt(@Nullable Holder holder, Vec3 from, Vec3 motion, double born) {
			this.holder = holder;
			this.from = from;
			this.way = motion.normalize();
			this.speed = motion.length() * 20;
			this.born = born;
		}

		Vec3 at(double distance) {
			double aside = Mth.clamp(1 - (distance - this.start) / MERGE, 0, 1);
			return this.from.add(this.way.scale(distance)).add(this.offset.scale(aside));
		}
	}

	public static final RenderStateDataKey<Stance> STANCE = RenderStateDataKey.create(() -> "spacecraft_mobs pose du fusil laser");
	private static final Map<Integer, Holder> HOLDERS = new HashMap<>();
	private static final Map<Integer, Bolt> BOLTS = new HashMap<>();
	private static final Set<String> CUT = Set.of("eclair", "cristal_vide", "cristal_plein", "cellule");
	private static final double BLEND = 0.14, FLASH = 0.08;
	/** Longueur d'un trait, et distance sur laquelle il passe du canon à la ligne de visée. */
	private static final double LENGTH = 0.5, MERGE = 26;
	private static final float SCALE = 0.5f;
	private static final KeyMapping RELOAD = new KeyMapping("key.spacecraft_mobs.recharger", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, KeyMapping.Category.register(SpaceCraftMobs.id("arme")));
	private static final Identifier WHITE = SpaceCraftMobs.id("textures/entity/rayon_olivine.png");
	private static long ticks;
	private static @Nullable Object world;

	private LaserClient() {}

	public static void initialize() {
		LaserRifle.renderer = consumer -> consumer.accept(new GeoRenderProvider() {
			private @Nullable LaserRenderer renderer;

			@Override
			public GeoItemRenderer<?> getGeoItemRenderer() {
				if (this.renderer == null)
					this.renderer = new LaserRenderer();

				return this.renderer;
			}
		});
		KeyMappingHelper.registerKeyMapping(RELOAD);
		ClientTickEvents.END_CLIENT_TICK.register(LaserClient::tick);
		ClientPreAttackCallback.EVENT.register((client, player, clicks) -> {
			if (!LaserRifle.held(player) || player.isSpectator())
				return false;

			if (clicks > 0 || client.options.keyAttack.isDown())
				shoot(player);

			return true;
		});
		ClientPlayNetworking.registerGlobalReceiver(LaserRifle.Bolt.TYPE, (bolt, context) -> {
			Holder holder = HOLDERS.get(bolt.shooter());

			// Le tireur a déjà lancé son animation ; les autres la voient commencer maintenant.
			if (holder != null && bolt.shooter() != context.player().getId())
				holder.begin("tir", now(0));

			BOLTS.put(bolt.id(), new Bolt(holder, bolt.from(), bolt.motion(), holder != null && holder.busy("tir") ? Math.max(now(0), holder.start + FLASH) : now(0)));
		});
		ClientPlayNetworking.registerGlobalReceiver(LaserRifle.Impact.TYPE, (impact, context) -> {
			Bolt bolt = BOLTS.get(impact.id());

			if (bolt != null)
				bolt.end = impact.at().subtract(bolt.from).dot(bolt.way);
		});
		ClientPlayNetworking.registerGlobalReceiver(LaserRifle.Reload.TYPE, (reload, context) -> {
			Holder holder = HOLDERS.get(reload.holder());

			if (holder != null && (reload.on() || holder.busy("rechargement")))
				holder.begin(reload.on() ? "rechargement" : null, now(0));
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> bolts(context.poseStack(), context.submitNodeCollector()));
		// En visant, le point du viseur remplace le réticule.
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (graphics, delta) -> {
			LocalPlayer player = Minecraft.getInstance().player;

			if (player == null || aim(player, 1) < 0.5f || !Minecraft.getInstance().options.getCameraType().isFirstPerson())
				vanilla.extractRenderState(graphics, delta);
		});
	}

	static double now(float partial) {
		return (ticks + partial) / 20.0;
	}

	static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
	}

	static @Nullable Holder holder(@Nullable LivingEntity entity) {
		return entity == null ? null : HOLDERS.get(entity.getId());
	}

	/** Part de la visée, de 0 à 1. */
	public static float aim(LivingEntity entity, float partial) {
		Holder holder = holder(entity);
		return holder == null ? 0 : smooth(Mth.lerp(partial, holder.aimO, holder.aim));
	}

	private static float smooth(float k) {
		return k * k * (3 - 2 * k);
	}

	// --- Chaque tick ------------------------------------------------------------------------------------

	private static void tick(Minecraft client) {
		// Un trait reste dans sa dimension.
		if (client.level != world) {
			world = client.level;
			BOLTS.clear();
		}

		if (client.level == null) {
			HOLDERS.clear();
			return;
		}

		if (client.isPaused())
			return;

		ticks++;
		double now = now(0);
		BOLTS.values().removeIf(bolt -> now > bolt.born + 60 || (now - bolt.born) * bolt.speed + bolt.start - LENGTH > bolt.end);

		for (Iterator<Integer> ids = HOLDERS.keySet().iterator(); ids.hasNext();)
			if (!(client.level.getEntity(ids.next()) instanceof LivingEntity entity) || !LaserRifle.held(entity))
				ids.remove();

		for (AbstractClientPlayer player : client.level.players()) {
			if (!LaserRifle.held(player))
				continue;

			Holder holder = HOLDERS.get(player.getId());

			if (holder == null) {
				holder = new Holder();
				holder.act = "equipement";
				holder.start = now;
				HOLDERS.put(player.getId(), holder);
			}

			boolean free = !holder.busy("rechargement", "equipement"), aiming = player.isUsingItem() && free;
			boolean running = player.isSprinting() && !aiming && holder.act == null;
			float speed = player.onGround() || running ? Math.min(1, player.walkAnimation.speed() * 1.6f) : 0;
			holder.aimO = holder.aim;
			holder.runO = holder.run;
			holder.walkO = holder.walk;
			holder.stillO = holder.still;
			holder.aim = Mth.approach(holder.aim, aiming ? 1 : 0, 0.22f);
			holder.run = Mth.approach(holder.run, running ? 1 : 0, 0.2f);
			holder.walk += (speed - holder.walk) * 0.4f;
			// Le corps suit le regard en visée et au tir, moins au repos.
			holder.still = Mth.approach(holder.still, aiming || holder.busy("tir") ? 1 : 0.4f, 0.15f);
			String mode = aiming ? "visee" : running ? "course" : speed > 0.25f ? "marche" : "tenue";

			if (!mode.equals(holder.mode)) {
				if (holder.act == null)
					holder.begin(null, now);

				holder.mode = mode;
			}
		}

		while (RELOAD.consumeClick())
			if (client.player != null && LaserRifle.held(client.player) && !client.player.isSpectator() && holder(client.player) instanceof Holder mine && !mine.busy("rechargement", "equipement"))
				ClientPlayNetworking.send(new LaserRifle.Request(true, 0, 0));
	}

	private static void shoot(LocalPlayer player) {
		Holder holder = holder(player);
		double now = now(0);

		if (holder == null || holder.busy("rechargement") || holder.busy("equipement") && now < holder.start + 0.75 || holder.busy("tir") && now < holder.start + LaserRifle.SHOT / 20.0)
			return;

		boolean loaded = LaserRifle.ammo(player.getMainHandItem()) > 0;

		// Vide : le serveur lance le rechargement, ou prévient qu'il n'y a plus de cristaux.
		if (!loaded && now < holder.start + LaserRifle.SHOT / 20.0)
			return;

		if (loaded)
			holder.begin("tir", now);
		else if (holder.act == null)
			holder.start = now;

		ClientPlayNetworking.send(new LaserRifle.Request(false, player.getYRot(), player.getXRot()));
	}

	// --- Poses --------------------------------------------------------------------------------------------

	/** Calcule la pose de l'arme et du corps à cet instant. */
	private static void update(Holder holder, float partial) {
		double now = now(partial);

		if (holder.act != null && now - holder.start >= LaserAnim.GUN.get(holder.act).length())
			holder.begin(null, now);

		boolean idle = holder.act == null;
		float t = (float)(now - holder.start);
		Map<String, Bone> gun = LaserAnim.sample(LaserAnim.GUN.get(idle ? "idle" : holder.act), idle ? (float)(now % 4) : t);
		Map<String, Bone> body = LaserAnim.sample(LaserAnim.BODY.get(idle ? holder.mode : holder.act), idle ? (float)(now % 28) : t);
		float k = (float)((now - holder.blend) / BLEND);

		if (k < 1 && !holder.oldGun.isEmpty()) {
			gun = LaserAnim.blend(holder.oldGun, gun, smooth(Mth.clamp(k, 0, 1)), CUT);
			body = LaserAnim.blend(holder.oldBody, body, smooth(Mth.clamp(k, 0, 1)), Set.of());
		}

		holder.gun = gun;
		holder.body = body;
	}

	static @Nullable Map<String, Bone> gun(@Nullable LivingEntity entity) {
		Holder holder = holder(entity);

		if (holder == null)
			return null;

		update(holder, partial());
		return holder.gun;
	}

	public static @Nullable Stance stance(LivingEntity entity, float partial) {
		Holder holder = holder(entity);

		if (holder == null || entity.isVisuallySwimming() || entity.isFallFlying() || entity.isSleeping())
			return null;

		update(holder, partial);
		return new Stance(holder.body, Mth.lerp(partial, holder.stillO, holder.still));
	}

	/** Bras, buste et tête du porteur ; le haut du corps tourne avec le regard. */
	public static void apply(HumanoidModel<?> model, HumanoidRenderState state, Stance stance) {
		float yaw = LaserAnim.rad(state.yRot), pitch = LaserAnim.rad(state.xRot) * stance.follow(), low = state.isCrouching ? 3.2f : 0;
		Bone body = stance.body().getOrDefault("body", LaserAnim.REST), head = stance.body().getOrDefault("head", LaserAnim.REST);
		Matrix3f look = new Matrix3f().rotationZYX(0, yaw, pitch);
		model.body.yRot = yaw + LaserAnim.rad(body.rot[1]);
		model.body.xRot += LaserAnim.rad(body.rot[0]);
		model.head.xRot += LaserAnim.rad(head.rot[0]) * (1 - Math.abs(state.xRot) / 90);
		model.head.zRot += LaserAnim.rad(head.rot[2]);
		arm(model.rightArm, stance.body().getOrDefault("right_arm", LaserAnim.REST), -5, look, low);
		arm(model.leftArm, stance.body().getOrDefault("left_arm", LaserAnim.REST), 5, look, low);
	}

	private static void arm(ModelPart part, Bone bone, float side, Matrix3f look, float low) {
		Vector3f shoulder = look.transform(new Vector3f(side + bone.pos[0], -bone.pos[1], bone.pos[2]));
		part.setPos(shoulder.x, shoulder.y + 2 + low, shoulder.z);
		Matrix3f turn = new Matrix3f(look).mul(new Matrix3f().rotationZYX(LaserAnim.rad(bone.rot[2]), LaserAnim.rad(bone.rot[1]), LaserAnim.rad(bone.rot[0])));
		Vector3f angles = turn.getEulerAnglesZYX(new Vector3f());
		part.setRotation(angles.x, angles.y, angles.z);
	}

	/** 3e personne : le repère est sur le bras droit ; le place sur la poignée du fusil, à la bonne taille. */
	public static void grip(PoseStack stack, @Nullable LivingEntity entity) {
		stack.mulPose(Axis.ZP.rotationDegrees(180));
		stack.translate(0, -9.5f / 16, 0);
		stack.mulPose(LaserAnim.GRIP);
		stack.scale(SCALE, SCALE, SCALE);
		stack.translate(0, 3f / 16, -6.5f / 16);
	}

	static void muzzle(Holder holder, PoseStack stack, boolean firstPerson) {
		stack.pushPose();

		if (firstPerson)
			LaserAnim.enter(stack, holder.gun, "racine", "arme", "canon", "bouche");
		else
			LaserAnim.enter(stack, holder.gun, "arme", "canon", "bouche");

		Vector3f at = stack.last().pose().transformPosition(new Vector3f());
		stack.popPose();
		var camera = Minecraft.getInstance().gameRenderer.mainCamera();

		// Les mains sont dessinées avec un champ de vision fixe : on ramène le point à celui du monde.
		if (firstPerson) {
			float ratio = (float)(Math.tan(Math.toRadians(camera.getFov() / 2)) / Math.tan(Math.toRadians(35)));
			Vector3f forward = new Vector3f(camera.forwardVector()), up = new Vector3f(camera.upVector()), left = new Vector3f(camera.leftVector());
			float f = at.dot(forward), u = at.dot(up) * ratio, l = at.dot(left) * ratio;
			at = forward.mul(f).add(up.mul(u)).add(left.mul(l));
		}

		holder.muzzle = camera.position().add(at.x, at.y, at.z);
	}

	public static void remember(LivingEntity entity, PoseStack stack) {
		Holder holder = holder(entity);

		if (holder != null)
			muzzle(holder, stack, false);
	}

	/** 1re personne : le fusil, puis les deux bras posés sur ses os main_droite et main_gauche. */
	public static void firstPerson(AbstractClientPlayer player, ItemStack stack, float lowered, float partial, PoseStack pose, SubmitNodeCollector collector, int light) {
		Minecraft client = Minecraft.getInstance();
		Holder holder = holder(player);

		if (holder == null)
			return;

		// La pile en main, à jour : celle du rendu a un tick de retard quand les munitions changent.
		ItemStack shown = LaserRifle.held(player) ? player.getMainHandItem() : stack;
		update(holder, partial);
		float aim = aim(player, partial), run = smooth(Mth.lerp(partial, holder.runO, holder.run)), walk = Mth.lerp(partial, holder.walkO, holder.walk) * (1 - aim), rest = 1 - aim;
		float step = (float)Math.sin(player.walkAnimation.position(partial) * 0.6662f);
		pose.pushPose();
		pose.translate((5.6f * rest + step * 0.3f * walk - 1.5f * run) / 16, (-6.6f + 0.83f * aim - Math.abs(step) * 0.35f * walk + 0.6f * run) / 16 - (LaserRifle.held(player) ? 0 : lowered * 0.8f),
				(-10.5f + 1.2f * aim) / 16);
		pose.mulPose(Axis.XP.rotationDegrees(1.5f * rest - 14 * run));
		pose.mulPose(Axis.YP.rotationDegrees(3.5f * rest + 38 * run));
		pose.mulPose(Axis.ZP.rotationDegrees(-rest + 12 * run));
		pose.scale(SCALE, SCALE, SCALE);
		muzzle(holder, pose, true);
		client.gameRenderer.itemInHandRenderer.renderItem(player, shown, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, pose, collector, light);

		if (!player.isInvisible() && client.getEntityRenderDispatcher().getRenderer(player) instanceof AvatarRenderer<?> renderer) {
			Identifier skin = player.getSkin().body().texturePath();
			boolean slim = player.getSkin().model() == PlayerModelType.SLIM;
			arm(pose, holder, "main_droite", slim, () -> renderer.renderRightHand(pose, collector, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE)));
			arm(pose, holder, "main_gauche", slim, () -> renderer.renderLeftHand(pose, collector, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE)));
		}

		pose.popPose();
	}

	private static void arm(PoseStack pose, Holder holder, String bone, boolean slim, Runnable draw) {
		boolean right = bone.equals("main_droite");
		float side = right ? -1 : 1, width = right ? 1.5f : 1.3f;
		pose.pushPose();
		LaserAnim.enter(pose, holder.gun, "racine", "arme", bone);
		pose.mulPose(Axis.XP.rotationDegrees(90));
		pose.scale(width, 2.2f, width);
		pose.mulPose(Axis.ZP.rotationDegrees(180));
		// Paume du bras à l'origine, puis on annule la légère inclinaison que le jeu donne aux bras.
		pose.translate(-side * (slim ? 5.5f : 6) / 16, -10f / 16, 0);
		pose.translate(side * 5 / 16, 2f / 16, 0);
		pose.mulPose(Axis.ZP.rotation(side * 0.1f));
		pose.translate(-side * 5 / 16, -2f / 16, 0);
		draw.run();
		pose.popPose();
	}

	// --- Traits d'énergie ---------------------------------------------------------------------------------

	private static void bolts(PoseStack stack, SubmitNodeCollector collector) {
		if (BOLTS.isEmpty())
			return;

		Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
		double now = now(partial());

		for (Bolt bolt : BOLTS.values()) {
			if (now < bolt.born)
				continue;

			if (bolt.offset == null) {
				Vec3 muzzle = bolt.holder == null || bolt.holder.muzzle == null ? bolt.from : bolt.holder.muzzle;
				bolt.start = Math.max(0, muzzle.subtract(bolt.from).dot(bolt.way));
				bolt.offset = muzzle.subtract(bolt.from.add(bolt.way.scale(bolt.start)));
			}

			// La tête s'arrête sur la cible, la queue la rattrape ; au départ, le trait s'étire hors du canon.
			double run = bolt.start + (now - bolt.born) * bolt.speed + 0.5, head = Math.min(run, bolt.end), tail = Math.max(bolt.start, run - LENGTH);

			if (head - tail < 0.05)
				continue;

			Vec3 a = bolt.at(tail), way = bolt.at(head).subtract(a), from = a.subtract(camera);
			float length = (float)way.length();
			stack.pushPose();
			stack.translate(from.x, from.y, from.z);
			stack.mulPose(new org.joml.Quaternionf().rotationTo(new Vector3f(0, 0, 1), way.toVector3f().normalize()));
			// Halo, gaine verte, cœur presque blanc : chacun plus court que le précédent, pour des bouts arrondis.
			collector.submitCustomGeometry(stack, RenderTypes.eyes(WHITE), (pose, buffer) -> {
				rod(pose, buffer, 0, length, 0.085f, 0x9CC52C, 0.3f);
				rod(pose, buffer, length * 0.03f, length * 0.97f, 0.055f, 0xB6E03A, 0.75f);
				rod(pose, buffer, length * 0.07f, length * 0.93f, 0.03f, 0xFBFFDC, 1);
			});
			stack.popPose();
		}
	}

	/** Barre à section carrée, fermée aux deux bouts. */
	private static void rod(PoseStack.Pose pose, VertexConsumer buffer, float start, float end, float r, int rgb, float alpha) {
		int color = (int)(alpha * 255) << 24 | rgb;
		float[][] corners = {{-r, -r}, {r, -r}, {r, r}, {-r, r}};

		for (int i = 0; i < 4; i++) {
			float[] a = corners[i], b = corners[(i + 1) % 4];
			corner(pose, buffer, a, start, color);
			corner(pose, buffer, a, end, color);
			corner(pose, buffer, b, end, color);
			corner(pose, buffer, b, start, color);
		}

		for (int i = 0; i < 4; i++)
			corner(pose, buffer, corners[i], start, color);

		for (int i = 3; i >= 0; i--)
			corner(pose, buffer, corners[i], end, color);
	}

	private static void corner(PoseStack.Pose pose, VertexConsumer buffer, float[] at, float z, int color) {
		buffer.addVertex(pose, at[0], at[1], z).setColor(color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
	}
}
