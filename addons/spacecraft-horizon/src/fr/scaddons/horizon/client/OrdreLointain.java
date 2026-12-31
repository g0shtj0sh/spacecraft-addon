package fr.scaddons.horizon.client;

import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiGeneratorPlan;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;
import com.spacecraft.space.SpaceDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

/**
 * Ordre des demandes de terrain lointain du joueur : une case grossière, une case de chunks complets, à tour de rôle, du plus
 * proche au plus loin dans chaque groupe. Sur Terre et dans l'espace : ailleurs une grande case est refusée puis coupée en quatre, et les
 * avancer ferait découper toute la carte.
 */
public final class OrdreLointain {
    /** Case grossière demandée sous les cases proches qui manquent : 16 x 16 chunks, une colonne pour 4 x 4 blocs. */
    private static final byte NIVEAU_DESSOUS = 8;

    private OrdreLointain() {
    }

    private static boolean actif(EDhApiGeneratorPlan plan) {
        var monde = Minecraft.getInstance().level;
        return plan.surfaceGenEnabled && monde != null && (monde.dimension() == Level.OVERWORLD || SpaceDimensions.isSpace(monde));
    }

    private static boolean grossiere(long position) {
        return DhSectionPos.getDetailLevel(position) > DhSectionPos.SECTION_MINIMUM_DETAIL_LEVEL;
    }

    /**
     * Tout près, Distant Horizons ne demande que des chunks complets : le relief grossier des cases suivantes arrivait avant eux et
     * laissait un vide en anneau autour du joueur. On ajoute la grande case grossière qui couvre chaque case proche manquante ; les
     * chunks complets la remplacent ensuite. {@code finies} évite de relire la base pour celles déjà couvertes.
     */
    public static void couvrirLePres(List<Long> cases, EDhApiGeneratorPlan plan, Set<Long> finies, Predicate<Long> dejaDemandee, Predicate<Long> manque) {
        if (!actif(plan)) return;
        Set<Long> dessous = new LinkedHashSet<>();
        for (Long c : cases) if (!grossiere(c)) dessous.add(DhSectionPos.convertToDetailLevel(c, NIVEAU_DESSOUS));
        cases.forEach(dessous::remove);
        for (Long d : dessous) {
            if (finies.contains(d) || dejaDemandee.test(d)) continue;
            if (manque.test(d)) cases.add(d);
            else finies.add(d);
        }
    }

    /** {@code cases} est déjà triée de la plus proche à la plus lointaine. */
    public static void alterner(List<Long> cases, EDhApiGeneratorPlan plan) {
        if (actif(plan)) melanger(cases);
    }

    static void melanger(List<Long> cases) {
        List<Long> grossieres = new ArrayList<>(), completes = new ArrayList<>();
        for (Long c : cases) (grossiere(c) ? grossieres : completes).add(c);
        cases.clear();
        for (int i = 0; i < Math.max(grossieres.size(), completes.size()); i++) {
            if (i < completes.size()) cases.add(completes.get(i));
            if (i < grossieres.size()) cases.add(grossieres.get(i));
        }
    }

    public static <T> Comparator<T> tour(Comparator<T> origine, ToLongFunction<T> position, boolean grossier, EDhApiGeneratorPlan plan) {
        if (!actif(plan)) return origine;
        return Comparator.<T>comparingInt(t -> grossiere(position.applyAsLong(t)) == grossier ? 0 : 1).thenComparing(origine);
    }
}
