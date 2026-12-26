package com.spacecraftmobs.client.compat;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraft.client.render.ship.ShipPartRenderers;
import com.spacecraft.client.render.ship.ShipRenderState;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftmobs.InhibitorBlockEntity;
import com.spacecraftmobs.client.InhibitorRenderer;
import com.spacecraftmobs.compat.Inhibitors;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Dessine les inhibiteurs à bord : SpaceCraft n'affiche que les blocs fixes et ses propres pièces animées. */
public final class ShipInhibitors implements ShipPartRenderers.ShipPartRenderer<List<ShipInhibitors.Part>> {
	public record Part(BlockPos pos, BlockEntityRenderState state) {}

	private final Map<ShipEntity, Map<BlockPos, InhibitorBlockEntity>> animated = new MapMaker().weakKeys().makeMap();

	@Override
	public @Nullable List<Part> extract(ShipEntity ship, ShipRenderState state, float partialTick) {
		InhibitorRenderer<?> renderer = InhibitorRenderer.current;
		List<BlockPos> blocks = Inhibitors.aboard(ship);

		if (blocks.isEmpty() || renderer == null) {
			animated.remove(ship);
			return null;
		}

		Map<BlockPos, InhibitorBlockEntity> mine = animated.computeIfAbsent(ship, key -> new HashMap<>());
		mine.keySet().retainAll(blocks);
		List<Part> parts = new ArrayList<>();

		for (BlockPos pos : blocks) {
			InhibitorBlockEntity block = mine.computeIfAbsent(pos, key -> new InhibitorBlockEntity(key, ship.getBlockState(key)));
			block.setLevel(ship.level());
			block.setBlockState(ship.getBlockState(pos));

			// En construction, c'est le modèle du bloc qu'on voit.
			if (!block.working())
				continue;

			int light = ship.getClientExtension() instanceof ClientShipState client ? client.sectionLight(SectionPos.asLong(pos)) : 0xF000F0;
			parts.add(new Part(pos, renderer.extract(block, partialTick, light)));
		}

		return parts;
	}

	@Override
	public void submit(List<Part> parts, ShipRenderState state, PoseStack poseStack, SubmitNodeCollector tasks) {
		InhibitorRenderer<?> renderer = InhibitorRenderer.current;

		if (renderer == null)
			return;

		for (Part part : parts) {
			poseStack.pushPose();
			poseStack.translate((float)part.pos().getX(), (float)part.pos().getY(), (float)part.pos().getZ());
			renderer.submitAboard(part.state(), poseStack, tasks);
			poseStack.popPose();
		}
	}
}
