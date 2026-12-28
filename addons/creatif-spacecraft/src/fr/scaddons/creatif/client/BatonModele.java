package fr.scaddons.creatif.client;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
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

/**
 * Modèle du bâton : icône dans l'inventaire, version simple au sol et chez les autres, corps détaillé et pinces animées pour celui qui le tient.
 * Chaque ouverture des pinces est un modèle cuit d'avance ; rien n'est écrit dans l'objet, donc rien ne part sur le réseau.
 */
public record BatonModele(ItemModel icone, List<ItemModel> simple, List<ItemModel> corps, List<ItemModel> repos, List<ItemModel> porte, ItemModel lueur)
        implements ItemModel {
    @Override
    public void update(ItemStackRenderState etat, ItemStack objet, ItemModelResolver r, ItemDisplayContext ou, @Nullable ClientLevel level,
            @Nullable ItemOwner tenant, int graine) {
        if (ou == ItemDisplayContext.GUI) {
            icone.update(etat, objet, r, ou, level, tenant, graine);
            return;
        }
        LivingEntity qui = tenant == null ? null : tenant.asLivingEntity();
        boolean enMain = qui != null && (ou.firstPerson() || ou == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || ou == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
        BatonClient.Porteur p = enMain ? BatonClient.PORTES.get(qui.getId()) : null;
        boolean detail = enMain && (ou.firstPerson() || qui == Minecraft.getInstance().player);
        int i = p == null ? 0 : 1;
        float o = detail ? BatonClient.ouverture(qui.getId()) : 0.0F;
        if (detail) {
            corps.get(i).update(etat, objet, r, ou, level, tenant, graine);
            List<ItemModel> pinces = p == null ? repos : porte;
            // Pendant la charge, les pinces vibrent d'un cran.
            float serre = p != null && p.charge != 0 && (net.minecraft.util.Util.getMillis() / 45 & 1) == 0 ? 0.17F : 0.0F;
            pinces.get(Math.round((o - serre * o) * (pinces.size() - 1))).update(etat, objet, r, ou, level, tenant, graine);
        } else {
            simple.get(i).update(etat, objet, r, ou, level, tenant, graine);
        }
        if (detail || p != null) {
            BatonLueur.courant = new BatonLueur.Vu(qui.getId(), ou.firstPerson(), detail, p != null, o, p == null ? 0.0F : BatonClient.charge(p));
            lueur.update(etat, objet, r, ou, level, tenant, graine);
            BatonLueur.courant = null;
        }
    }

    public record Unbaked(ItemModel.Unbaked icone, List<ItemModel.Unbaked> simple, List<ItemModel.Unbaked> corps, List<ItemModel.Unbaked> repos,
            List<ItemModel.Unbaked> porte, ItemModel.Unbaked lueur) implements ItemModel.Unbaked {
        public static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ItemModels.CODEC.fieldOf("icone").forGetter(Unbaked::icone),
            ItemModels.CODEC.listOf(2, 2).fieldOf("simple").forGetter(Unbaked::simple),
            ItemModels.CODEC.listOf(2, 2).fieldOf("corps").forGetter(Unbaked::corps),
            ItemModels.CODEC.listOf(2, 16).fieldOf("pinces_repos").forGetter(Unbaked::repos),
            ItemModels.CODEC.listOf(2, 16).fieldOf("pinces_porte").forGetter(Unbaked::porte),
            ItemModels.CODEC.fieldOf("lueur").forGetter(Unbaked::lueur)).apply(i, Unbaked::new));

        @Override public MapCodec<Unbaked> type() { return CODEC; }

        @Override
        public ItemModel bake(ItemModel.BakingContext c, Matrix4fc m) {
            return new BatonModele(icone.bake(c, m), cuire(simple, c, m), cuire(corps, c, m), cuire(repos, c, m), cuire(porte, c, m), lueur.bake(c, m));
        }

        private static List<ItemModel> cuire(List<ItemModel.Unbaked> l, ItemModel.BakingContext c, Matrix4fc m) {
            return l.stream().map(x -> x.bake(c, m)).toList();
        }

        @Override
        public void resolveDependencies(Resolver r) {
            Stream.of(List.of(icone, lueur), simple, corps, repos, porte).flatMap(List::stream).forEach(x -> x.resolveDependencies(r));
        }
    }
}
