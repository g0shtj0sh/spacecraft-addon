package com.spacecraftmobs.client.laser;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.DefaultedItemGeoModel;
import com.geckolib.renderer.GeoItemRenderer;
import com.geckolib.renderer.base.BoneSnapshots;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer;
import com.spacecraftmobs.LaserRifle;
import com.spacecraftmobs.SpaceCraftMobs;
import com.spacecraftmobs.client.laser.LaserAnim.Bone;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.ItemOwner;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/** Modèle du fusil : les os suivent {@link LaserClient}, les voyants et la cellule suivent les cristaux chargés. */
final class LaserRenderer extends GeoItemRenderer<LaserRifle> {
	private record View(Map<String, Bone> pose, boolean firstPerson, int ammo) {}

	private static final DataTicket<View> VIEW = DataTicket.create("spacecraft_mobs_fusil", View.class);

	LaserRenderer() {
		super(new DefaultedItemGeoModel<>(SpaceCraftMobs.id("olivine_laser")));
		// Même couche lumineuse que les créatures : celle de GeckoLib fige l'écran avec un shader.
		withRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected @Nullable RenderType getRenderType(GeoRenderState state) {
				return RenderTypes.eyes(getTextureResource(state));
			}
		});
	}

	@Override
	public void addRenderData(LaserRifle rifle, RenderData data, GeoRenderState state, float partial) {
		ItemOwner owner = data.itemOwner();
		boolean hand = data.renderPerspective().firstPerson() || data.renderPerspective().name().startsWith("THIRD_PERSON");
		Map<String, Bone> pose = hand && owner != null ? LaserClient.gun(owner.asLivingEntity()) : null;

		if (pose == null)
			pose = LaserAnim.sample(LaserAnim.GUN.get("idle"), (float)(LaserClient.now(LaserClient.partial()) % 4));

		state.addGeckolibData(VIEW, new View(pose, data.renderPerspective().firstPerson(), LaserRifle.ammo(data.itemStack())));
	}

	@Override
	public void adjustModelBonesForRender(RenderPassInfo<GeoRenderState> info, BoneSnapshots snapshots) {
		View view = info.renderState().getGeckolibData(VIEW);

		if (view == null)
			return;

		view.pose().forEach((name, bone) -> {
			// L'os racine ne sert qu'à la 1re personne : ailleurs, ce sont les bras du joueur qui bougent.
			if (name.equals("racine") && !view.firstPerson() || name.startsWith("main_"))
				return;

			snapshots.ifPresent(name, snapshot -> {
				snapshot.setTranslation(bone.pos[0], bone.pos[1], bone.pos[2]);
				snapshot.setRotation(-LaserAnim.rad(bone.rot[0]), -LaserAnim.rad(bone.rot[1]), LaserAnim.rad(bone.rot[2]));
				snapshot.setScale(bone.scale[0], bone.scale[1], bone.scale[2]);

				if (bone.scale[0] < 0.002f) {
					snapshot.skipRender(true);
					snapshot.skipChildrenRender(true);
				}
			});
		});

		for (int led = Math.max(0, view.ammo()) + 1; led <= LaserRifle.CELL; led++)
			snapshots.ifPresent("led" + led, snapshot -> snapshot.skipRender(true));

		// Plus un seul cristal : la cellule est grise.
		if (view.ammo() == 0) {
			snapshots.ifPresent("cristal_plein", snapshot -> snapshot.skipRender(true));
			snapshots.ifPresent("cristal_vide", snapshot -> snapshot.setScale(1, 1, 1).skipRender(false).skipChildrenRender(false));
		}
	}
}
