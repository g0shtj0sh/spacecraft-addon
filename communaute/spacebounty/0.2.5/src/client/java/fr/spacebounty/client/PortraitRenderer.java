package fr.spacebounty.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.MapCodec;
import java.util.function.Consumer;
import net.minecraft.client.renderer.PlayerSkinRenderCache;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/** Le visage de la cible sur l'écran ambre de la plaque. */
record PortraitRenderer(PlayerSkinRenderCache skins) implements SpecialModelRenderer<PlayerSkin> {
	@Override
	public @Nullable PlayerSkin extractArgument(ItemStack stack) {
		ResolvableProfile profile = stack.get(DataComponents.PROFILE);
		return profile == null ? null : Skins.of(profile, skins);
	}

	@Override
	public void submit(@Nullable PlayerSkin skin, PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
		if (skin != null) {
			int tint = Holo.AMBER.tint(255);
			out.submitCustomGeometry(pose, Holo.AMBER.of(skin.body().texturePath()), (at, b) -> {
				face(at, b, 8, 8.76F, overlay, tint);
				face(at, b, 40, 8.80F, overlay, tint);
			});
		}
	}

	private static void face(PoseStack.Pose at, VertexConsumer b, int u, float z, int overlay, int tint) {
		float x0 = 5.4F / 16, x1 = 10.6F / 16, y0 = 4.7F / 16, y1 = 9.9F / 16;
		corner(at, b, x0, y0, z / 16, u, 16, overlay, tint);
		corner(at, b, x1, y0, z / 16, u + 8, 16, overlay, tint);
		corner(at, b, x1, y1, z / 16, u + 8, 8, overlay, tint);
		corner(at, b, x0, y1, z / 16, u, 8, overlay, tint);
	}

	private static void corner(PoseStack.Pose at, VertexConsumer b, float x, float y, float z, int u, int v, int overlay, int tint) {
		b.addVertex(at, x, y, z).setColor(tint).setUv(u / 64F, v / 64F).setOverlay(overlay).setLight(0xF000F0).setNormal(at, 0, 1, 0);
	}

	@Override
	public void getExtents(Consumer<Vector3fc> out) {
		out.accept(new Vector3f(0.2F, 0, 0.45F));
		out.accept(new Vector3f(0.8F, 1, 0.55F));
	}

	record Unbaked() implements SpecialModelRenderer.Unbaked<PlayerSkin> {
		static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

		@Override
		public SpecialModelRenderer<PlayerSkin> bake(BakingContext context) {
			return new PortraitRenderer(context.playerSkinRenderCache());
		}

		@Override
		public MapCodec<Unbaked> type() {
			return CODEC;
		}
	}
}
