package fr.scaddons.robotprinter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraft.blueprint.BlueprintData;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import org.jspecify.annotations.Nullable;

/**
 * Travail sur un vaisseau déjà là. Réparation : « reference » et les blocs à refaire ; les matériaux sont dans le séquestre de la station, comme pour une
 * impression : depart = tout ce qui a été payé, donc depart - séquestre = ce qui est monté. Recyclage : recolte = ce qui est déjà démonté.
 * Ce compte est aussi noté sur le vaisseau ({@link Carnet}).
 */
final class Mission {
    static final Codec<Mission> CODEC = RecordCodecBuilder.create(i -> i.group(
        UUIDUtil.CODEC.fieldOf("vaisseau").forGetter(m -> m.vaisseau),
        Codec.STRING.optionalFieldOf("nom", "").forGetter(m -> m.nom),
        Reference.CODEC.optionalFieldOf("reference").forGetter(m -> Optional.ofNullable(m.reference)),
        Codec.LONG.listOf().optionalFieldOf("a_faire", List.of()).forGetter(m -> m.aFaire),
        Lot.CODEC.optionalFieldOf("depart").forGetter(m -> plein(m.depart)),
        Lot.CODEC.optionalFieldOf("recolte").forGetter(m -> plein(m.recolte)),
        Lot.CODEC.optionalFieldOf("sur").forGetter(m -> plein(m.sur)),
        Codec.INT.optionalFieldOf("total", 0).forGetter(m -> m.total),
        Codec.INT.optionalFieldOf("blocs", 0).forGetter(m -> m.blocs),
        UUIDUtil.CODEC.fieldOf("cle").forGetter(m -> m.cle)).apply(i, (v, n, r, a, d, c, s, t, b, cle) -> {
            Mission m = new Mission(v, n, r.orElse(null), a, d.orElseGet(Lot::new), c.orElseGet(Lot::new), s.orElseGet(Lot::new), t);
            m.blocs = b;
            m.cle = cle;
            return m;
        }));

    final UUID vaisseau;
    final String nom;
    /** null : recyclage. */
    final @Nullable Reference reference;
    final List<Long> aFaire;
    Lot depart, recolte;
    /** La récolte à la dernière écriture commune du vaisseau et de la station : sûre même si le vaisseau ne revient jamais après un arrêt brutal. */
    Lot sur;
    int total;
    /** Recyclage : blocs encore à démonter avec l'accord du joueur. S'il y en a plus (vaisseau fusionné, construction), on lui redemande. 0 : pas encore compté. */
    int blocs;
    /** Ce travail-là, dans le carnet du vaisseau. */
    UUID cle = UUID.randomUUID();
    @Nullable Demontage demontage;

    private Mission(UUID vaisseau, String nom, @Nullable Reference reference, List<Long> aFaire, Lot depart, Lot recolte, Lot sur, int total) {
        this.vaisseau = vaisseau;
        this.nom = nom;
        this.reference = reference;
        this.aFaire = aFaire;
        this.depart = depart;
        this.recolte = recolte;
        this.sur = sur;
        this.total = total;
    }

    static Mission reparer(UUID vaisseau, String nom, Reference reference, Chantier c, Lot paye) {
        return new Mission(vaisseau, nom, reference, c.unites.stream().map(u -> u.pos().asLong()).toList(), paye.copie(), new Lot(), new Lot(), c.unites.size());
    }

    static Mission recycler(UUID vaisseau, String nom, Lot depart) {
        return new Mission(vaisseau, nom, null, List.of(), depart, new Lot(), new Lot(), 0);
    }

    private static Optional<Lot> plein(Lot l) {
        return l.vide() ? Optional.empty() : Optional.of(l);
    }

    boolean recycle() {
        return reference == null;
    }

    /** Les blocs à refaire, dans l'ordre choisi au lancement ; null si le plan est devenu illisible. */
    @Nullable Chantier chantier() {
        BlueprintData plan = reference == null ? null : reference.plan();
        if (plan == null) return null;
        Chantier tout = Chantier.abord(plan, reference.transform());
        List<Chantier.Unite> l = new ArrayList<>();
        Set<Integer> pris = new HashSet<>();
        for (long k : aFaire) {
            int i = tout.cases.get(k);
            if (i >= 0 && pris.add(i)) l.add(tout.unites.get(i));
        }
        return l.isEmpty() ? null : tout.avec(l);
    }
}
