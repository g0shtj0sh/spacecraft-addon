package fr.spacebounty.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.spacebounty.Signal;
import fr.spacebounty.SpaceBounty;
import java.util.function.Consumer;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.PlayerSkinRenderCache;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Unit;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/** La cible en lumière au-dessus du traqueur. En icône, seulement son visage : il reste lisible dans une case. */
final class HologramRenderer implements SpecialModelRenderer<HologramRenderer.View> {
	record View(@Nullable PlayerSkin skin, boolean lost) {
	}

	private final Model.Simple wide, slim, head;
	private final PlayerSkinRenderCache skins;
	private final Unbaked shape;

	private HologramRenderer(BakingContext context, Unbaked shape) {
		var body = context.entityModelSet().bakeLayer(ModelLayers.PLAYER);
		wide = new Model.Simple(body, Holo.BLUE::of);
		slim = new Model.Simple(context.entityModelSet().bakeLayer(ModelLayers.PLAYER_SLIM), Holo.BLUE::of);
		head = new Model.Simple(context.entityModelSet().bakeLayer(ModelLayers.PLAYER).getChild("head"), Holo.BLUE::of);
		skins = context.playerSkinRenderCache();
		this.shape = shape;
	}

	@Override
	public View extractArgument(ItemStack stack) {
		ResolvableProfile profile = stack.get(DataComponents.PROFILE);
		return new View(profile == null ? null : Skins.of(profile, skins), stack.getOrDefault(SpaceBounty.SIGNAL, Signal.LOST).radius() == 0);
	}

	@Override
	public void submit(@Nullable View view, PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
		if (view == null || view.skin == null) {
			return;
		}
		boolean lost = view.lost, bust = shape.bust;
		float time = Util.getMillis() % 1_000_000L / 1000F, floor = shape.height / 16F;
		Holo look = lost ? Holo.LOST : Holo.BLUE;
		// Signal perdu : l'image décroche par moments et glisse de côté.
		boolean glitch = lost && !bust && Math.sin(time * 11) + Math.sin(time * 4.7F) > 1.1;
		int alpha = bust ? 255 : glitch ? 90 : lost ? 190 : 232;
		int beam = lost ? 0xFF7A66 : 0x54B9FF;
		float tall = bust ? 0.34F : 0.74F, low = bust ? 0.07F : 0.12F, high = bust ? 0.20F : 0.33F;
		out.submitCustomGeometry(pose, RenderTypes.debugFilledBox(), (at, buffer) -> {
			for (int i = 0; i < 4; i++) {
				float s = i < 2 ? 1 : -1;
				boolean x = i % 2 == 0;
				side(at, buffer, x, s, floor, floor + tall, low, high, (lost ? 0x38 : 0x4C) << 24 | beam, beam);
			}
		});
		pose.pushPose();
		if (bust) {
			pose.translate(0.5F, floor + 0.03F, 0.5F);
			pose.mulPose(Axis.YP.rotationDegrees(24));
			pose.scale(0.64F, -0.64F, -0.64F);
			out.submitModel(head, Unit.INSTANCE, pose, look.of(view.skin.body().texturePath()), 0xF000F0, overlay, look.tint(alpha), null, outline, null);
		} else {
			pose.translate(0.5F + (glitch ? 0.02F : 0), floor + 0.03F + 0.008F * (float) Math.sin(time * 1.8F), 0.5F);
			pose.mulPose(Axis.YP.rotationDegrees(time * 40 % 360));
			// Le modèle de joueur a la tête en bas et les pieds à 1,5 bloc de son origine.
			pose.scale(0.36F, -0.36F, -0.36F);
			pose.translate(0, -1.501F, 0);
			out.submitModel(view.skin.model() == PlayerModelType.SLIM ? slim : wide, Unit.INSTANCE, pose, look.of(view.skin.body().texturePath()), 0xF000F0, overlay, look.tint(alpha), null, outline, null);
		}
		pose.popPose();
	}

	/** Une face du faisceau, qui s'évase et s'éteint vers le haut. Visible des deux côtés. */
	private static void side(PoseStack.Pose at, VertexConsumer b, boolean alongX, float s, float y0, float y1, float low, float high, int bottom, int top) {
		float[][] p = {{-low, y0, low * s}, {low, y0, low * s}, {high, y1, high * s}, {-high, y1, high * s}};
		for (int k = 0; k < 8; k++) {
			int i = k < 4 ? k : 7 - k;
			float u = p[i][0] + 0.5F, v = p[i][2] + 0.5F;
			b.addVertex(at, alongX ? u : v, p[i][1], alongX ? v : u).setColor(i < 2 ? bottom : top & 0xFFFFFF);
		}
	}

	@Override
	public void getExtents(Consumer<Vector3fc> out) {
		out.accept(new Vector3f(0.2F, 0, 0.2F));
		out.accept(new Vector3f(0.8F, 1.05F, 0.8F));
	}

	record Unbaked(boolean bust, float height) implements SpecialModelRenderer.Unbaked<View> {
		static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.BOOL.optionalFieldOf("bust", false).forGetter(Unbaked::bust),
			Codec.FLOAT.fieldOf("height").forGetter(Unbaked::height)).apply(i, Unbaked::new));

		@Override
		public SpecialModelRenderer<View> bake(BakingContext context) {
			return new HologramRenderer(context, this);
		}

		@Override
		public MapCodec<Unbaked> type() {
			return CODEC;
		}
	}
}
