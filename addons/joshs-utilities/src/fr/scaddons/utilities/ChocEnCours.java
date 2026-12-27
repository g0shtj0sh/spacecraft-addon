package fr.scaddons.utilities;
import java.util.ArrayDeque;

/**
 * Quel choc SpaceCraft est-il en train d'infliger ? Une explosion ou une collision frappe beaucoup de blocs, un par un et parfois sur plusieurs ticks :
 * cette identité permet au bouclier qu'elle rompt de l'absorber en entier, et elle seule. Personne = un coup isolé (balle, flamme), qui est un choc à lui tout seul.
 * Fil du serveur seulement.
 */
public final class ChocEnCours {
    /** Une collision : ses contacts continuent sur les ticks suivants, avec une nouvelle identité à chaque fois. */
    public record Collision(Object source) { }
    private static final ArrayDeque<Object> PILE = new ArrayDeque<>();
    private ChocEnCours() { }
    public static void entrer(Object choc) { PILE.push(choc); }
    public static void sortir() { PILE.poll(); }
    public static Object lequel() { return PILE.peek(); }
    /** Rien ne traverse un tick : si une erreur a coupé un choc au milieu, on repart de zéro. */
    static void vider() { PILE.clear(); }
}
