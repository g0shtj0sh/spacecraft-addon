package fr.scaddons.horizon.lointain;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Chunks dont un bloc vient de changer, à redonner à Distant Horizons. Lui n'écoute que le chargement d'un chunk, son
 * enregistrement et les clics du joueur : un bloc cassé par une foreuse de vaisseau, un autre joueur ou une explosion restait
 * dessiné au loin. Les blocs sont groupés par chunk ; aucune classe de Distant Horizons n'est citée ici.
 */
public final class Changements {
    /** Suivi posé sur chaque chunk par {@code TrancheMixin}. Temps en ticks de la file ; -1 = rien à envoyer. */
    public static final class Suivi {
        int premier = -1, dernier, reprise, envoi = Integer.MIN_VALUE / 2, rafale;
    }

    public interface Tranche {
        Suivi sc_horizon$suivi();
    }

    private static final int CALME = 20, RAFALE = 15, OUBLI = 400, REPRISE = 20, PAR_TICK = 8;

    /** Une file par côté : celle du serveur (ou du solo), celle du joueur sur un serveur. {@code null} = rien à suivre. */
    public static volatile Changements serveur, client;

    private final BiPredicate<LevelChunk, Boolean> envoyer;
    private final int attente, attenteLongue;
    private final List<LevelChunk> suivis = new ArrayList<>();
    private int maintenant;

    /**
     * @param attente ticks entre deux envois d'un chunk qui change sans arrêt ; @param attenteLongue la même chose quand cela
     * dure (une machine qui pose et casse toujours les mêmes blocs) ; @param envoyer faux = réessayer plus tard
     */
    public Changements(int attente, int attenteLongue, BiPredicate<LevelChunk, Boolean> envoyer) {
        this.attente = attente;
        this.attenteLongue = attenteLongue;
        this.envoyer = envoyer;
    }

    /** Appelé à chaque bloc posé ou cassé, donc le plus court possible. Un simple changement d'état (lampe, redstone) est ignoré. */
    public static void noter(LevelChunk chunk, BlockState avant, BlockState apres) {
        if (avant == null || avant.getBlock() == apres.getBlock()) return;
        Changements file = chunk.getLevel().isClientSide() ? client : serveur;
        if (file != null) file.ajouter(chunk);
    }

    private synchronized void ajouter(LevelChunk chunk) {
        Suivi s = ((Tranche) chunk).sc_horizon$suivi();
        s.dernier = maintenant;
        if (s.premier >= 0) return;
        s.premier = s.reprise = maintenant;
        if (maintenant - s.envoi > OUBLI) s.rafale = 0;
        suivis.add(chunk);
    }

    public synchronized void tick() {
        maintenant++;
        int restants = PAR_TICK;
        for (int i = suivis.size() - 1; i >= 0 && restants > 0; i--) {
            LevelChunk chunk = suivis.get(i);
            Suivi s = ((Tranche) chunk).sc_horizon$suivi();
            int delai = s.rafale < RAFALE ? attente : attenteLongue;
            if (maintenant < s.reprise || maintenant - s.envoi < delai || maintenant - s.dernier < CALME && maintenant - s.premier < delai) continue;
            restants--;
            if (envoyer.test(chunk, false)) {
                s.envoi = maintenant;
                s.rafale++;
            } else {   // plus tard, sans prendre la place des autres ni perdre le changement
                s.reprise = maintenant + REPRISE;
                continue;
            }
            retirer(i, s);
        }
    }

    /** Le chunk s'en va : dernier moment pour donner son vrai contenu. */
    public synchronized void decharger(LevelChunk chunk) {
        Suivi s = ((Tranche) chunk).sc_horizon$suivi();
        if (s.premier < 0) return;
        envoyer.test(chunk, true);
        int i = suivis.indexOf(chunk);
        if (i >= 0) retirer(i, s);
    }

    public synchronized void vider() {
        for (LevelChunk c : suivis) ((Tranche) c).sc_horizon$suivi().premier = -1;
        suivis.clear();
    }

    private void retirer(int i, Suivi s) {
        s.premier = -1;
        LevelChunk fin = suivis.removeLast();
        if (i < suivis.size()) suivis.set(i, fin);
    }
}
