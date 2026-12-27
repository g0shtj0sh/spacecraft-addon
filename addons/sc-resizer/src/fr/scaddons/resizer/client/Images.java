package fr.scaddons.resizer.client;

import com.mojang.blaze3d.platform.Transparency;
import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.content.block.armor.shape.ConnectedTiles;
import com.spacecraft.paint.PaintFinish;
import fr.scaddons.resizer.ResizerMod;
import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;

/** Images des modèles : celles de SpaceCraft, lues dans son jar au chargement (rien n'est recopié chez nous), plus celle de notre escalier. */
final class Images {
    static final int VARIANTES = 18, SEULE = 17;

    /** Une armure dans un état : 47 tuiles raccordées, les mêmes teintables. */
    record Armure(BakedQuad.MaterialInfo[] tuiles, BakedQuad.MaterialInfo[] teintees, Material.Baked particule, int drapeaux) {}

    record CleArmure(ArmorMaterial m, boolean abimee) implements ModelBaker.SharedOperationKey<Armure> {
        @Override
        public Armure compute(ModelBaker b) {
            String base = "block/connected/" + m.texture() + (abimee ? "_damaged" : "") + "_";
            BakedQuad.MaterialInfo[] a = new BakedQuad.MaterialInfo[ConnectedTiles.COUNT], t = new BakedQuad.MaterialInfo[a.length];
            int d = 0;
            for (int i = 0; i < a.length; i++) {
                Identifier image = sc(base + String.format(Locale.ROOT, "%02d", i));
                a[i] = info(b, image, -1, 0);
                t[i] = info(b, image, 0, 0);
                d |= a[i].flags() | t[i].flags();
            }
            return new Armure(a, t, b.materials().get(new Material(sc("block/" + m.texture() + (abimee ? "_damaged" : ""))), () -> ResizerMod.ID), d);
        }
    }

    /** Une image simple pour toute la case (paliers « ossature » et « en cours »). */
    record CleSimple(Identifier image) implements ModelBaker.SharedOperationKey<BakedQuad.MaterialInfo> {
        @Override
        public BakedQuad.MaterialInfo compute(ModelBaker b) {
            return info(b, image, -1, 0);
        }
    }

    record CleParticule(Identifier image) implements ModelBaker.SharedOperationKey<Material.Baked> {
        @Override
        public Material.Baked compute(ModelBaker b) {
            return b.materials().get(new Material(image), () -> ResizerMod.ID);
        }
    }

    /** Finitions du pistolet à peinture : fond teinté et, parfois, reflet par-dessus. */
    record Finitions(Map<PaintFinish, BakedQuad.MaterialInfo[]> fonds, Map<PaintFinish, BakedQuad.MaterialInfo[]> reflets, int drapeaux) {}

    record CleFinitions() implements ModelBaker.SharedOperationKey<Finitions> {
        @Override
        public Finitions compute(ModelBaker b) {
            Map<PaintFinish, BakedQuad.MaterialInfo[]> fonds = new EnumMap<>(PaintFinish.class), reflets = new EnumMap<>(PaintFinish.class);
            int d = 0;
            for (PaintFinish f : PaintFinish.values()) if (f != PaintFinish.STANDARD) {
                BakedQuad.MaterialInfo[] fond = new BakedQuad.MaterialInfo[VARIANTES], reflet = new BakedQuad.MaterialInfo[VARIANTES];
                for (int v = f.framed() ? 0 : SEULE; v < VARIANTES; v++) {
                    fond[v] = info(b, finition("texture", f, v), 0, f.emission());
                    d |= fond[v].flags();
                    Identifier dessus = finition("overlayTexture", f, v);
                    if (dessus == null) continue;
                    reflet[v] = info(b, dessus, -1, f.emission());
                    d |= reflet[v].flags();
                }
                fonds.put(f, fond);
                reflets.put(f, reflet);
            }
            return new Finitions(fonds, reflets, d);
        }
    }

    /** Nom de l'image d'une finition, demandé à SpaceCraft plutôt que recopié : sa classe n'est pas publique, d'où la réflexion (au chargement seulement). */
    private static Identifier finition(String methode, PaintFinish f, int variante) {
        try {
            Method m = Class.forName("com.spacecraft.client.render.connected.PaintTileset").getDeclaredMethod(methode, PaintFinish.class, int.class);
            m.setAccessible(true);
            return (Identifier) m.invoke(null, f, variante);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("SpaceCraft a changé ses images de peinture", e);
        }
    }

    static Identifier sc(String chemin) {
        return Identifier.fromNamespaceAndPath("spacecraft", chemin);
    }

    static BakedQuad.MaterialInfo info(ModelBaker b, Identifier image, int teinte, int lumiere) {
        Material.Baked m = b.materials().get(new Material(image), () -> ResizerMod.ID + " " + image);
        Transparency t = m.sprite().contents().transparency();
        return b.interner().materialInfo(BakedQuad.MaterialInfo.of(m, t, teinte, true, lumiere));
    }

    private Images() {}
}
