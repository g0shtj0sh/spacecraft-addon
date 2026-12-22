package fr.scaddons.socle.client;

import com.spacecraft.client.projection.ClientProjections;
import fr.scaddons.socle.Canal;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.client.mixin.ProjectionAccess;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Couleurs dans l'hologramme du projecteur de SpaceCraft. Le Core garde les marques des plans reçus
 * (MarquesPlanPayload) ; chaque addon dit quelle teinte donne une marque ou un état (peinture, violet du créatif).
 * L'hologramme garde sa couleur de statut (à poser, flottant...) mélangée à la teinte : on voit les deux.
 */
public final class Hologramme {
    private Hologramme() {}

    /** Teinte ARGB d'un bloc du plan (marques du Core à cette case), ou -1 si cet addon n'a rien à dire. */
    public interface Teinte {
        int teinte(BlockState state, int marques);
    }

    private static final List<Teinte> TEINTES = new CopyOnWriteArrayList<>();
    /** id du plan -> ses marques (positions du plan) ; les 32 derniers plans reçus. */
    private static final Map<UUID, Marques> PLANS = java.util.Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Marques> e) {
            return size() > 32;
        }
    });
    /** origine de la grille d'une projection -> marques en coordonnées de grille (lues par le maillage, autre fil). */
    private static final Map<Long, Long2IntOpenHashMap> GRILLES = new ConcurrentHashMap<>();
    private static final Long2IntOpenHashMap SANS_MARQUES = new Long2IntOpenHashMap();
    private static final ThreadLocal<VueHologramme> EN_COURS = new ThreadLocal<>();

    public static void ajouter(Teinte t) {
        TEINTES.add(t);
    }

    public static void recu(UUID plan, Marques m) {
        PLANS.put(plan, m);
    }

    public static void vider() {
        PLANS.clear();
        GRILLES.clear();
        A_REFAIRE.clear();
    }

    /** Projections à remailler (fil du client seulement). */
    private static final Set<ClientProjections.Projection> A_REFAIRE = new HashSet<>();

    /**
     * Redessine les hologrammes affichés : à appeler (fil du client) après un réglage qui change le rendu.
     * L'ancien dessin reste visible jusqu'à ce que le nouveau soit prêt.
     */
    public static void redessiner() {
        A_REFAIRE.addAll(ClientProjections.all());
    }

    /** Chaque tick : une projection en plein maillage attend sa fin, sinon ce maillage (ancien réglage) resterait affiché. */
    static void tick() {
        if (A_REFAIRE.isEmpty()) return;
        A_REFAIRE.removeIf(p -> {
            ProjectionAccess a = (ProjectionAccess) (Object) p;
            if (a.sca$enCours()) return false;
            a.sca$modeles(null); // SpaceCraft refait le maillage quand le jeu de modèles n'est plus le même
            return true;
        });
    }

    public static Marques duPlan(UUID plan) {
        return PLANS.get(plan);
    }

    public static void grille(BlockPos origine, Long2IntOpenHashMap g) {
        if (g == null || g.isEmpty()) GRILLES.remove(origine.asLong());
        else GRILLES.put(origine.asLong(), g);
    }

    /** Début / fin d'un maillage (fil du maillage) : marques de la grille de cette origine. */
    public static void debut(BlockPos origine, List<?> cells) {
        EN_COURS.set(new VueHologramme(cells, GRILLES.getOrDefault(origine.asLong(), SANS_MARQUES)));
    }

    public static void fin() {
        EN_COURS.remove();
    }

    private static BlockPos position(BlockPos origine, float ox, float oy, float oz) {
        return origine.offset(Math.round(ox), Math.round(oy), Math.round(oz));
    }

    /** Modèle d'une case pendant le maillage : case = origine + décalage (ox, oy, oz). */
    public static BlockStateModel modele(BlockStateModel modele, BlockPos origine, float ox, float oy, float oz) {
        VueHologramme v = EN_COURS.get();
        return v == null ? modele : v.modele(position(origine, ox, oy, oz), modele);
    }

    /** Couleur d'un quad pendant le maillage. */
    public static int couleur(int statut, int teinteQuad, BlockPos origine, BlockState state, float ox, float oy, float oz) {
        VueHologramme v = EN_COURS.get();
        if (statut == CONFLIT || TEINTES.isEmpty() || v == null) return statut;
        int marques = v.marque(position(origine, ox, oy, oz));
        // éclats, rouille, cadre de vitre : couleurs gardées si le bloc est peint. Un bloc non peint suit la règle commune :
        // violet s'il est créatif, sinon statut (Creatif enveloppe aussi les blocs normaux : choisi() seul ne suffit pas)
        if (teinteQuad == -1 && v.choisi() && teinte(state, Canal.CREATIF.ecrire(marques, 0)) != -1) return melange(statut, -1);
        return couleur(statut, state, marques);
    }

    /** Couleur des cases en conflit (rouge de SpaceCraft) : jamais teintée. */
    private static final int CONFLIT = -2130752179;

    /** Couleur d'un quad de l'hologramme : statut (ARGB de SpaceCraft) mélangé à la teinte du bloc. */
    public static int couleur(int statut, BlockState state, int marques) {
        int t = teinte(state, marques);
        return t == -1 ? statut : melange(statut, t);
    }

    /** Première teinte donnée par un addon, ou -1. */
    private static int teinte(BlockState state, int marques) {
        for (Teinte x : TEINTES) {
            int t = x.teinte(state, marques);
            if (t != -1) return t;
        }
        return -1;
    }

    private static int melange(int statut, int t) {
        int r = mix(statut >> 16, t >> 16), g = mix(statut >> 8, t >> 8), b = mix(statut, t);
        return (statut & 0xFF000000) | r << 16 | g << 8 | b;
    }

    private static int mix(int statut, int teinte) {
        return ((statut & 0xFF) * 30 + (teinte & 0xFF) * 70) / 100; // 70 % de la teinte : la couleur se lit bien
    }
}
