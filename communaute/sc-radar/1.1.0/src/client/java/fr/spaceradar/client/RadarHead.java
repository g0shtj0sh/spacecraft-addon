package fr.spaceradar.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.grid.construction.MultiCellBlock;
import fr.spaceradar.RadarBlock;
import fr.spaceradar.RadarBlockEntity;
import fr.spaceradar.RadarBlocks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** La parabole : elle prend son élan quand le radar s'allume, et ralentit doucement quand il s'éteint. */
final class RadarHead {
	/** Radians par seconde, à la vitesse normale : un tour par recherche. */
	private static final double SPEED = 2 * Math.PI * 20 / RadarBlockEntity.TURN;
	/** Secondes pour prendre toute sa vitesse, puis pour s'arrêter. */
	private static final double WARM = 1.6, COOL = 3.0;
	/** L'horloge recule parfois un peu (le serveur la recale) : sous cet écart, la parabole attend au lieu de refaire le même chemin. */
	private static final double SLIP = 5.0;
	/** Le haut du socle, et l'axe de la parabole dans l'empreinte de 2 × 2 cases. */
	private static final float AXIS_X = 1.0F, AXIS_Y = 1.375F, AXIS_Z = 1.125F;
	private static final RenderType SHEET = RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS);
	private static final RandomSource RANDOM = RandomSource.create(42L);
	private static final int[] NO_TINT = new int[0];
	private static final Map<Long, Spin> SPINS = new HashMap<>();
	/** Les vitesses réglées, par rapport à la normale. */
	private static final Map<Long, Double> PACES = new HashMap<>();

	private static final class Spin {
		private double angle, speed, at = Double.NaN;
	}

	private RadarHead() {
	}

	static void clear() {
		SPINS.clear();
		PACES.clear();
	}

	/** La vitesse réglée sur ce radar, en tours par minute. */
	static void pace(long key, int speed) {
		PACES.put(key, (double) speed / RadarBlockEntity.SPEED);
	}

	/** L'angle de la parabole de ce radar à cet instant, en secondes de jeu. */
	static float angle(long key, boolean lit, double time) {
		Spin spin = SPINS.computeIfAbsent(key, each -> new Spin());
		double pace = PACES.getOrDefault(key, 1.0), goal = lit ? SPEED * pace : 0;
		if (Double.isNaN(spin.at)) {
			spin.speed = goal; // déjà en marche quand on arrive
			spin.angle = 0.42;
		} else if (time <= spin.at && time > spin.at - SLIP) {
			return (float) spin.angle;
		} else if (time > spin.at) {
			double dt = time - spin.at, before = spin.speed;
			spin.speed = before < goal ? Math.min(goal, before + SPEED * Math.max(1, pace) * dt / WARM) : Math.max(goal, before - SPEED * Math.max(1, pace) * dt / COOL);
			spin.angle = (spin.angle + (before + spin.speed) / 2 * dt) % (2 * Math.PI);
		}
		spin.at = time;
		return (float) spin.angle;
	}

	/** Où regarde la parabole, dans le repère de sa grille. Le modèle est déjà tourné de 24 degrés. */
	static Vec3 facing(BlockState state, float angle) {
		double turn = Math.toRadians(24) - angle;
		Vector3f way = FootprintBlock.orientation(state).rotation().toQuaternion().transform(new Vector3f((float) -Math.sin(turn), 0, (float) -Math.cos(turn)));
		return new Vec3(way.x, way.y, way.z);
	}

	/** De 0, arrêté, à 1, à la vitesse normale, et jusqu'à 3. */
	static float pace(long key) {
		Spin spin = SPINS.get(key);
		return spin == null ? 1 : (float) Mth.clamp(spin.speed / SPEED, 0, 3);
	}

	static boolean carries(BlockState state) {
		return state.getBlock() instanceof RadarBlock && !MultiCellBlock.isSecondary(state) && BuildStage.of(state) != BuildStage.FRAME;
	}

	/** L'origine de la pile est le coin de la case principale. */
	static void submit(PoseStack pose, SubmitNodeCollector collector, BlockState state, float angle, int light) {
		BuildStage stage = BuildStage.of(state);
		Block part = stage == BuildStage.PARTIAL ? RadarBlocks.HEAD_PARTIAL : stage == BuildStage.DAMAGED ? RadarBlocks.HEAD_DAMAGED
			: state.getValue(RadarBlock.LIT) ? RadarBlocks.HEAD : RadarBlocks.HEAD_OFF;
		List<BlockStateModelPart> parts = new ArrayList<>();
		BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(part.defaultBlockState());
		RANDOM.setSeed(42L);
		model.collectParts(RANDOM, parts);
		if (parts.isEmpty()) {
			return;
		}
		pose.pushPose();
		pose.translate(0.5F, 0.5F, 0.5F);
		pose.mulPose(new Quaternionf(FootprintBlock.orientation(state).rotation().toQuaternion()));
		pose.translate(AXIS_X - 0.5F, AXIS_Y - 0.5F, AXIS_Z - 0.5F);
		pose.mulPose(Axis.YP.rotation(-angle));
		pose.translate(-0.5F, -0.25F, -0.5F); // le pivot du modèle, abaissé pour tenir dans les limites de Minecraft
		collector.submitBlockModel(pose, SHEET, parts, NO_TINT, light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}
}
