package fr.scaddons.smoothships.mixin;

import fr.scaddons.smoothships.EtatLointain;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

/** Si la classe de SpaceCraft n'a plus la forme attendue, aucun mixin ne s'applique : le jeu démarre, sans nous. */
public final class Retrait implements IMixinConfigPlugin {
	private static final String MAILLAGE = "com.spacecraft.client.render.ship.ShipLayerMesh";
	private boolean reconnu, lointain;

	@Override
	public void onLoad(String paquet) {
		lointain = EtatLointain.possible();
		try {
			ClassNode c = MixinService.getService().getBytecodeProvider().getClassNode(MAILLAGE);
			reconnu = champ(c, "quadShades", "[B") && champ(c, "colors", "[I") && champ(c, "lights", "[I")
				&& c.methods.stream().anyMatch(m -> m.name.equals("emit") && m.desc.equals("(Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/vertex/VertexConsumer;I[F)V"));
		} catch (IOException | ClassNotFoundException | RuntimeException e) {
			reconnu = false;
		}
		if (!reconnu) System.err.println("[sc_smooth_ships] SpaceCraft has changed: its own ship rendering is kept.");
	}

	private static boolean champ(ClassNode c, String nom, String type) {
		return c.fields.stream().anyMatch(f -> f.name.equals(nom) && f.desc.equals(type) && (f.access & Opcodes.ACC_STATIC) == 0);
	}

	@Override public boolean shouldApplyMixin(String cible, String mixin) { return mixin.endsWith("LointainMixin") ? lointain : reconnu && (!mixin.endsWith("IrisFarMixin") || FabricLoader.getInstance().isModLoaded("iris")); }
	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> miennes, Set<String> autres) {}
	@Override public List<String> getMixins() { return null; }
	@Override public void preApply(String cible, ClassNode c, String mixin, IMixinInfo info) {}
	@Override public void postApply(String cible, ClassNode c, String mixin, IMixinInfo info) {}
}
