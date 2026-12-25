package fr.scaddons.robotprinter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/** Ce qu'un joueur a mis de sa poche. Dépôt : « plan » dit pour quel plan (null : juste à lui rendre). Pendant un chantier : ce qu'il y a mis. */
record Apport(UUID qui, String nom, Optional<UUID> plan, Lot lot) {
    static final Codec<Apport> CODEC = RecordCodecBuilder.create(i -> i.group(
        UUIDUtil.CODEC.fieldOf("qui").forGetter(Apport::qui),
        Codec.STRING.optionalFieldOf("nom", "").forGetter(Apport::nom),
        UUIDUtil.CODEC.optionalFieldOf("plan").forGetter(Apport::plan),
        Lot.CODEC.fieldOf("lot").forGetter(Apport::lot)).apply(i, Apport::new));

    static void noter(List<Apport> l, UUID qui, String nom, @Nullable UUID plan, Item item, int n) {
        if (n <= 0) return;
        Optional<UUID> p = Optional.ofNullable(plan);
        for (Apport a : l) if (a.qui.equals(qui) && a.plan.equals(p)) { a.lot.ajouter(item, n); return; }
        Apport a = new Apport(qui, nom, p, new Lot());
        a.lot.ajouter(item, n);
        l.add(a);
    }

    /** Chacun reprend au plus ce qu'il a apporté ; s'il n'y en a pas assez pour tous, chacun sa part. Ce qui reste, personne ne l'a apporté : il est rendu ici. */
    static Lot partager(List<Apport> apports, Lot rendu, List<Apport> vers) {
        Lot reste = rendu.copie();
        for (var e : rendu.compte().entrySet()) {
            Item item = e.getKey();
            long apporte = 0;
            for (Apport a : apports) apporte += a.lot.de(item);
            if (apporte == 0) continue;
            int n = (int) Math.min(e.getValue(), apporte), donne = 0;
            int[] parts = new int[apports.size()];
            for (int i = 0; i < parts.length; i++) donne += parts[i] = (int) ((long) apports.get(i).lot.de(item) * n / apporte);
            for (int i = 0; donne < n; i = (i + 1) % parts.length) if (parts[i] < apports.get(i).lot.de(item)) { parts[i]++; donne++; }
            for (int i = 0; i < parts.length; i++) noter(vers, apports.get(i).qui, apports.get(i).nom, null, item, parts[i]);
            reste.retirer(item, n);
        }
        return reste;
    }
}
