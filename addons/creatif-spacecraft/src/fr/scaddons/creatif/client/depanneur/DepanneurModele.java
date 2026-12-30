package fr.scaddons.creatif.client.depanneur;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

/** Icône dans l'inventaire ; modèle détaillé et son écran pour celui qui le tient ; version simple au sol et chez les autres. */
public record DepanneurModele(ItemModel icone, ItemModel simple, ItemModel main, ItemModel ecran) implements ItemModel {
	@Override
	public void update(ItemStackRenderState etat, ItemStack objet, ItemModelResolver r, ItemDisplayContext ou, @Nullable ClientLevel level, @Nullable ItemOwner tenant, int graine) {
		if (ou == ItemDisplayContext.GUI) { icone.update(etat, objet, r, ou, level, tenant, graine); return; }
		LivingEntity qui = tenant == null ? null : tenant.asLivingEntity();
		boolean enMain = ou.firstPerson() || ou == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || ou == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
		if (qui != null && enMain && (ou.firstPerson() || qui == Minecraft.getInstance().player)) {
			main.update(etat, objet, r, ou, level, tenant, graine);
			ecran.update(etat, objet, r, ou, level, tenant, graine);
		} else simple.update(etat, objet, r, ou, level, tenant, graine);
	}

	public record Unbaked(ItemModel.Unbaked icone, ItemModel.Unbaked simple, ItemModel.Unbaked main, ItemModel.Unbaked ecran) implements ItemModel.Unbaked {
		public static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			ItemModels.CODEC.fieldOf("icone").forGetter(Unbaked::icone), ItemModels.CODEC.fieldOf("simple").forGetter(Unbaked::simple),
			ItemModels.CODEC.fieldOf("main").forGetter(Unbaked::main), ItemModels.CODEC.fieldOf("ecran").forGetter(Unbaked::ecran)).apply(i, Unbaked::new));

		@Override public MapCodec<Unbaked> type() { return CODEC; }

		@Override public ItemModel bake(ItemModel.BakingContext c, Matrix4fc m) { return new DepanneurModele(icone.bake(c, m), simple.bake(c, m), main.bake(c, m), ecran.bake(c, m)); }

		@Override public void resolveDependencies(Resolver r) { Stream.of(icone, simple, main, ecran).forEach(x -> x.resolveDependencies(r)); }
	}
}
