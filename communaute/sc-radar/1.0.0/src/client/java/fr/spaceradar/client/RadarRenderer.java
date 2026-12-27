package fr.spaceradar.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraft.content.block.multicell.FootprintBlock;
import fr.spaceradar.RadarBlock;
import fr.spaceradar.RadarBlockEntity;
import fr.spaceradar.RadarPayloads;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** La parabole d'un radar posé dans le monde. */
final class RadarRenderer implements BlockEntityRenderer<RadarBlockEntity, RadarRenderer.State> {
	static final class State extends BlockEntityRenderState {
		private @Nullable BlockState block;
		private float angle;
		private int light;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(RadarBlockEntity radar, State state, float partial, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay crumbling) {
		BlockEntityRenderer.super.extractRenderState(radar, state, partial, camera, crumbling);
		Level level = radar.getLevel();
		BlockState block = radar.getBlockState();
		state.block = level != null && RadarHead.carries(block) ? block : null;
		if (state.block != null) {
			state.angle = RadarHead.angle(RadarPayloads.key(null, radar.getBlockPos()), block.getValue(RadarBlock.LIT), (level.getGameTime() + partial) / 20.0);
			state.light = LightCoordsUtil.max(LightCoordsUtil.getLightCoords(level, radar.getBlockPos()),
				LightCoordsUtil.getLightCoords(level, radar.getBlockPos().relative(FootprintBlock.up(block), 2)));
		}
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.block != null) {
			RadarHead.submit(pose, collector, state.block, state.angle, state.light);
		}
	}

	/** La parabole dépasse la case principale. */
	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return 96;
	}
}
