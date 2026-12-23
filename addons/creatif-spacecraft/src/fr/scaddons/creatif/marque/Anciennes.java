package fr.scaddons.creatif.marque;

import com.spacecraft.ship.ShipEntity;
import fr.scaddons.creatif.Creatif;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.impl.attachment.AttachmentRegistryImpl;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.ValueInput;

/**
 * Reprise du violet écrit avant la 0.8.0. Il partageait un entier avec la peinture, dans les données de l'ancien module commun
 * (« sc_addons_core ») : SpaceCraft 0.3.0 convertit la peinture et oublie le reste, on lit donc notre bit avant lui.
 * Le mod « sc_reprise_030 » en a peut-être mis une copie de côté (« garde ») : elle est reprise aussi.
 */
public final class Anciennes {
    private Anciennes() {}

    public static final String CORE = "sc_addons_core";
    /** Bit du violet dans l'ancien entier. */
    public static final int VIOLET = 1 << 5;
    private static final String GARDE = "sc_reprise_030:garde";
    /** Écrite en clair : lire MarquesMonde.ID enregistrerait l'attachement, impossible hors jeu (tests). */
    static final String CLE = Creatif.MOD_ID + ":violet";

    /** Marques { p, v } dont la valeur porte ce bit ; jamais null, jamais d'exception. */
    public static Marques lire(Tag t, int bit) {
        Marques out = new Marques();
        if (t == null) return out;
        Marques.CODEC.parse(NbtOps.INSTANCE, t).result().ifPresent(m -> m.forEach((p, v) -> {
            if ((v & bit) != 0) out.set(p, 1);
        }));
        return out;
    }

    private static void garde(Tag t, Marques out) {
        if (t instanceof CompoundTag g) for (long p : g.getLongArray("violet").orElse(new long[0])) out.set(p, 1);
    }

    /** Un chunk sauvegardé, avant sa lecture : l'ancien violet passe dans notre donnée. */
    public static void chunk(CompoundTag racine) {
        if (!(racine.get("fabric:attachments") instanceof CompoundTag att)) return;
        Marques m = lire(att.get(CORE + ":marques"), VIOLET);
        if (att.get(GARDE) instanceof CompoundTag g) {
            garde(g, m);
            g.remove("violet"); // repris une seule fois : un bloc créatif cassé ensuite ne doit pas revenir
            if (g.isEmpty()) att.remove(GARDE);
        }
        if (m.isEmpty()) return;
        String cle = CLE;
        m = Marques.fusion(m, lire(att.get(cle), 1));
        att.put(cle, Marques.CODEC.encodeStart(NbtOps.INSTANCE, m).getOrThrow());
    }

    /** Un vaisseau sauvegardé sans notre clé. */
    public static Marques vaisseau(ShipEntity ship, ValueInput input) {
        Marques m = lire(input.read(CORE, CompoundTag.CODEC).orElse(null), VIOLET);
        input.read("fabric:attachments", CompoundTag.CODEC).ifPresent(a -> garde(a.get(GARDE), m));
        try {
            // mis de côté à l'instant, pendant cette même lecture
            AttachmentType<?> type = AttachmentRegistryImpl.get(Identifier.parse(GARDE));
            if (type != null && ((AttachmentTarget) ship).getAttached(type) instanceof CompoundTag g) garde(g, m);
        } catch (RuntimeException | LinkageError e) {
            Creatif.log("violet mis de côté illisible : " + e);
        }
        return m;
    }
}
