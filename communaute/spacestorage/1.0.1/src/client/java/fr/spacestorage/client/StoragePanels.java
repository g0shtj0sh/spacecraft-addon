package fr.spacestorage.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import fr.spacestorage.StorageBlock;
import fr.spacestorage.StoragePayloads;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

/** Les chiffres en direct sur l'écran des stockages centraux, dans le monde comme à bord d'un vaisseau. */
final class StoragePanels {
	private static final double SEE_DISTANCE = 32.0;
	/** Taille d'un point de texte ; l'écran fait 72 x 60 points, soit 3 points par pixel de sa texture. */
	private static final float POINT = 1.0F / 96.0F, HALF = 28.5F, NAME = 0.75F;
	/** L'écran est en retrait de la façade. */
	private static final double DEPTH = 0.5 - 1.4 / 16.0 + 0.004;

	private record Key(int ship, BlockPos pos) {
	}

	/** Les textes sont préparés à la réception, pas à chaque image. */
	private static final class Panel {
		final List<Label> labels;
		final int bars, color;

		Panel(StoragePayloads.Panel from) {
			Font font = Minecraft.getInstance().font;
			labels = new java.util.ArrayList<>();
			if (from.containers() == 0 && from.total() == 0) {
				List<FormattedCharSequence> split = font.split(Component.translatable("gui.spacestorage.alone"), (int) (HALF * 2));
				for (int i = 0; i < split.size(); i++) {
					labels.add(new Label(split.get(i), -font.width(split.get(i)) / 2.0F, i * 11 - split.size() * 5.5F + 2, 1.0F, LogicUi.AMBER));
				}
				bars = -1;
				color = 0;
				return;
			}
			double part = from.slots() == 0 ? 0 : (double) from.used() / from.slots();
			color = part >= 0.95 ? LogicUi.BAD : part >= 0.75 ? LogicUi.AMBER : LogicUi.CYAN;
			bars = (int) Math.ceil(part * 10);
			row(font, "containers", Integer.toString(from.containers()), -18.0F, 0xFFFFFFFF);
			row(font, "items", StorageScreen.exact(from.total()), -7.0F, 0xFFFFFFFF);
			row(font, "full", from.slots() == 0 ? "-" : (int) Math.floor(part * 100) + " %", 4.0F, color);
		}

		private void row(Font font, String key, String value, float y, int color) {
			FormattedCharSequence name = Component.translatable("gui.spacestorage." + key).getVisualOrderText();
			FormattedCharSequence number = Component.literal(value).getVisualOrderText();
			labels.add(new Label(name, -HALF, y + (1 - NAME) * 7, NAME, 0xFF8FB4C4));
			// Un nombre trop long se resserre au lieu de dépasser.
			float scale = Math.min(1.0F, (HALF * 2 - font.width(name) * NAME - 3) / font.width(number));
			labels.add(new Label(number, HALF - (font.width(number) - 1) * scale, y + (1 - scale) * 7, scale, color));
		}
	}

	private record Label(FormattedCharSequence text, float x, float y, float scale, int color) {
	}

	private static final Map<Key, Panel> PANELS = new HashMap<>();
	private static @Nullable ClientLevel known;

	private StoragePanels() {
	}

	static void receive(StoragePayloads.Panel panel) {
		follow(Minecraft.getInstance().level);
		PANELS.put(new Key(panel.ship(), panel.pos()), new Panel(panel));
	}

	private static void follow(@Nullable ClientLevel level) {
		if (known != level) {
			known = level;
			PANELS.clear();
		}
	}

	static void collect(LevelRenderContext context) {
		if (PANELS.isEmpty()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		follow(level);
		if (level == null) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		float partial = ShipPose.partial;
		for (Iterator<Map.Entry<Key, Panel>> each = PANELS.entrySet().iterator(); each.hasNext();) {
			Map.Entry<Key, Panel> entry = each.next();
			Key key = entry.getKey();
			ShipEntity ship = key.ship < 0 ? null : level.getEntity(key.ship) instanceof ShipEntity found ? found : null;
			BlockState state = key.ship < 0 ? level.getBlockState(key.pos) : ship == null ? null : ship.getBlockState(key.pos);
			if (state == null || !(state.getBlock() instanceof StorageBlock)) {
				each.remove();
				continue;
			}
			if (state.getValue(StorageBlock.LIT) && BuildStage.of(state) == BuildStage.COMPLETE) {
				draw(context, entry.getValue(), key.pos, state.getValue(StorageBlock.FACING), ship == null ? null : ShipPose.of(ship, partial), camera);
			}
		}
	}

	private static void draw(LevelRenderContext context, Panel panel, BlockPos pos, Direction facing, @Nullable ShipTransform pose, Vec3 camera) {
		Vec3 out = facing.getUnitVec3();
		// Le haut de l'image, comme le modèle du bloc le tourne.
		Vec3 up = facing == Direction.UP ? new Vec3(0, 0, 1) : facing == Direction.DOWN ? new Vec3(0, 0, -1) : new Vec3(0, 1, 0);
		Vec3 center = Vec3.atCenterOf(pos).add(out.scale(DEPTH));
		if (pose != null) {
			center = pose.toWorld(center);
			out = pose.toWorldDir(out);
			up = pose.toWorldDir(up);
		}
		Vec3 eye = camera.subtract(center);
		if (eye.lengthSqr() > SEE_DISTANCE * SEE_DISTANCE || eye.dot(out) <= 0) {
			return;
		}
		Vec3 right = up.cross(out);
		PoseStack stack = context.poseStack();
		stack.pushPose();
		stack.mulPose(new Matrix4f(
			(float) right.x * POINT, (float) right.y * POINT, (float) right.z * POINT, 0,
			(float) -up.x * POINT, (float) -up.y * POINT, (float) -up.z * POINT, 0,
			(float) out.x * POINT, (float) out.y * POINT, (float) out.z * POINT, 0,
			(float) -eye.x, (float) -eye.y, (float) -eye.z, 1));
		if (panel.bars >= 0) {
			context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.debugFilledBox(), (at, buffer) -> {
				for (int i = 0; i < 10; i++) {
					rect(at, buffer, -HALF + i * 5.8F, 18, -HALF + i * 5.8F + 4.8F, 21, i < panel.bars ? panel.color : 0xFF142F4E);
				}
			});
		}
		for (Label label : panel.labels) {
			stack.pushPose();
			stack.translate(label.x, label.y, 0);
			stack.scale(label.scale, label.scale, 1);
			context.submitNodeCollector().submitText(stack, 0, 0, label.text, false, Font.DisplayMode.POLYGON_OFFSET, 0xF000F0, label.color, 0, 0);
			stack.popPose();
		}
		stack.popPose();
	}

	/** Un rectangle, dans les deux sens : l'image est retournée par rapport au monde. */
	private static void rect(PoseStack.Pose at, VertexConsumer buffer, float x0, float y0, float x1, float y1, int color) {
		float[] xs = {x0, x0, x1, x1}, ys = {y0, y1, y1, y0};
		for (int k = 0; k < 8; k++) {
			int i = k < 4 ? k : 7 - k;
			buffer.addVertex(at, xs[i], ys[i], 0).setColor(color);
		}
	}
}
