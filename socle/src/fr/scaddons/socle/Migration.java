package fr.scaddons.socle;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

/**
 * Reprise AUTOMATIQUE des anciens mondes (addons d'avant le socle, qui ajoutaient des propriétés d'état aux blocs
 * de SpaceCraft : sc_painter, sc_creatif). Ces propriétés sont lues dans le NBT BRUT, avant que le jeu ne le décode
 * (le jeu les ignore ensuite : elles disparaissent du bloc à la prochaine sauvegarde) et deviennent des marques.
 * - chunks : SerializableChunkData.parse (les marques sont écrites dans « fabric:attachments », lues ensuite par Fabric) ;
 * - vaisseaux : ShipBlockStorage.decode (les marques vont dans le stockage du vaisseau).
 * Rien n'est réécrit sur le disque par ce code : la reprise est refaite à chaque chargement tant que le chunk
 * n'a pas été sauvegardé de nouveau (même résultat), puis il n'y a plus rien à reprendre.
 */
public final class Migration {
    private Migration() {}

    private static final List<Migrateur> MIGRATEURS = new CopyOnWriteArrayList<>();
    public static final AtomicLong BLOCS_REPRIS = new AtomicLong();
    public static final AtomicLong SECTIONS_ILLISIBLES = new AtomicLong();
    public static final AtomicLong CHUNKS_REPRIS = new AtomicLong();

    /**
     * Un addon déclare comment reprendre ses anciennes propriétés.
     * Reçoit une entrée de palette { Name, Properties } ; renvoie les marques à poser sur tous les blocs de cette
     * entrée (0 = rien). Il peut aussi MODIFIER l'entrée (ex. renommer une vitre peinte en bloc à nous).
     */
    public interface Migrateur {
        int migrer(CompoundTag entree);
    }

    public static void ajouter(Migrateur m) {
        MIGRATEURS.add(m);
    }

    public static boolean actif() {
        return !MIGRATEURS.isEmpty();
    }

    /** Sections d'un chunk sauvegardé : marques à poser (positions du monde). */
    public static Marques chunk(CompoundTag racine) {
        if (MIGRATEURS.isEmpty()) return null;
        ListTag sections = racine.getListOrEmpty("sections");
        if (sections.isEmpty()) return null;
        int cx = racine.getIntOr("xPos", 0), cz = racine.getIntOr("zPos", 0);
        Marques out = null;
        for (Tag t : sections) {
            if (!(t instanceof CompoundTag sec)) continue;
            CompoundTag states = sec.getCompoundOrEmpty("block_states");
            int sy = sec.getByteOr("Y", (byte) 0);
            out = section(states, cx << 4, sy << 4, cz << 4, out);
        }
        if (out != null) {
            long n = CHUNKS_REPRIS.incrementAndGet();
            // journal court : les 3 premiers chunks, puis un point tous les 500 (/socle stats donne le total)
            if (n <= 3) Socle.log("reprise d'un ancien chunk (" + cx + ", " + cz + ") : " + out.size() + " bloc(s) marqué(s)");
            else if (n % 500 == 0) Socle.log(n + " anciens chunks repris (" + BLOCS_REPRIS.get() + " blocs)");
        }
        return out;
    }

    /** Sections d'un vaisseau sauvegardé (« blocks » de l'entité, ou d'un plan) : marques en coordonnées locales. */
    public static Marques vaisseau(Tag blocks) {
        if (MIGRATEURS.isEmpty() || !(blocks instanceof CompoundTag c)) return null;
        Marques out = null;
        for (Tag t : c.getListOrEmpty("sections")) {
            if (!(t instanceof CompoundTag sec)) continue;
            int[] p = sec.getIntArray("pos").orElse(null);
            if (p == null || p.length != 3) continue;
            out = section(sec.getCompoundOrEmpty("states"), p[0] << 4, p[1] << 4, p[2] << 4, out);
        }
        return out;
    }

    /** Une section 16x16x16 au format de PalettedContainer : { palette: [...], data: long[] }. */
    private static Marques section(CompoundTag states, int ox, int oy, int oz, Marques out) {
        ListTag palette = states.getListOrEmpty("palette");
        int n = palette.size();
        if (n == 0) return out;
        int[] parEntree = new int[n];
        boolean any = false;
        for (int i = 0; i < n; i++) {
            if (!(palette.get(i) instanceof CompoundTag e)) continue;
            int m = 0;
            for (Migrateur mg : MIGRATEURS) m |= mg.migrer(e);
            parEntree[i] = m;
            any |= m != 0;
        }
        if (!any) return out;
        if (out == null) out = new Marques();
        if (n == 1) {
            for (int i = 0; i < 4096; i++) put(out, ox, oy, oz, i, parEntree[0]);
            return out;
        }
        long[] data = states.getLongArray("data").orElse(null);
        int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(n - 1));
        int parLong = 64 / bits;
        if (data == null || data.length != (4096 + parLong - 1) / parLong) {
            SECTIONS_ILLISIBLES.incrementAndGet();
            Socle.log("section illisible en " + ox + " " + oy + " " + oz + " (palette " + n + ", données "
                + (data == null ? -1 : data.length) + ") : marques non reprises");
            return out;
        }
        long mask = (1L << bits) - 1;
        for (int i = 0; i < 4096; i++) {
            long word = data[i / parLong];
            int idx = (int) ((word >>> ((i % parLong) * bits)) & mask);
            if (idx < n) put(out, ox, oy, oz, i, parEntree[idx]);
        }
        return out;
    }

    private static void put(Marques out, int ox, int oy, int oz, int i, int m) {
        if (m == 0) return;
        int x = i & 15, z = (i >> 4) & 15, y = i >> 8;
        out.set(BlockPos.asLong(ox + x, oy + y, oz + z), m);
        BLOCS_REPRIS.incrementAndGet();
    }

    /** Écrit les marques reprises dans « fabric:attachments » du chunk (fusion avec ce qui y est déjà). */
    public static void ecrireDansChunk(CompoundTag racine, Marques reprises) {
        CompoundTag att = racine.getCompoundOrEmpty("fabric:attachments");
        String cle = SocleMonde.ID.toString();
        Marques deja = att.get(cle) == null ? null
            : Marques.CODEC.parse(NbtOps.INSTANCE, att.get(cle)).result().orElse(null);
        Marques tout = Marques.fusion(reprises, deja); // ce qui est déjà en attachement l'emporte
        att.put(cle, Marques.CODEC.encodeStart(NbtOps.INSTANCE, tout).getOrThrow());
        racine.put("fabric:attachments", att);
    }
}
