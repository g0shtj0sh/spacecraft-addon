package fr.scaddons.robotprinter.client;

import fr.scaddons.robotprinter.Phase;
import fr.scaddons.robotprinter.Robot;
import fr.scaddons.robotprinter.client.Animations.Animation;
import fr.scaddons.robotprinter.client.Animations.Pose;
import java.util.random.RandomGenerator;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Un robot vu par ce client : où il est, ce qu'il regarde, et son humeur à lui. Positions dans le repère du monde, comptées depuis la station. */
final class RobotVivant {
    private static final int FONDU = 6;
    private static final float VITESSE_MAX = 1.3F, REGARD = 9;

    private final RandomGenerator alea;
    Robot robot;
    Vec3 pos, avant;
    float lacet, lacetAvant, tangage, tangageAvant, helice, heliceAvant;
    private String anim = "sommeil", animAvant = "sommeil";
    private int depuis, figeAvant;
    /** Réaction en cours (ticks restants), réaction prévue (ticks avant qu'elle parte), et prochain changement d'humeur de fond. */
    private int reaction, retard, fond, muet, ennui;
    private @Nullable Phase prevue;
    private @Nullable String visageAuTravail;
    /** Au travail et assez près pour souder. */
    boolean soude;

    RobotVivant(Robot robot, Vec3 socle, float face, RandomGenerator alea) {
        this.robot = robot;
        this.alea = alea;
        pos = avant = socle;
        lacet = lacetAvant = face;
        depuis = alea.nextInt(200);
        ennui = alea.nextInt(100, 400);
    }

    private static final String[] RIEN = {};

    /** Première réaction à un événement qui touche toute l'équipe : chacun tire la sienne. */
    private static String[] surLeCoup(Phase p) {
        return switch (p) {
            case IMPRESSION -> new String[] {"accueil", "accueil", "surprise", "fete"};
            case MANQUE -> new String[] {"panique"};
            case BLOQUE -> new String[] {"surprise", "surprise", "colere"};
            case ATTENTE -> new String[] {"panne", "surprise", "triste"};
            case ASSEMBLAGE_REFUSE -> new String[] {"colere", "triste", "surprise"};
            case FINI -> new String[] {"fete"};
            case SUITE -> new String[] {"accueil", "repos_en_vol"};
            default -> RIEN;
        };
    }

    /** Humeur de fond tant que ça dure. */
    private static String[] ensuite(Phase p) {
        return switch (p) {
            case MANQUE -> new String[] {"triste", "triste", "colere", "panique", "repos_en_vol"};
            case BLOQUE -> new String[] {"colere", "colere", "triste", "repos_en_vol", "repos_en_vol"};
            case ATTENTE -> new String[] {"sommeil", "sommeil", "triste", "panne"};
            case ASSEMBLAGE_REFUSE -> new String[] {"triste", "triste", "colere", "repos_en_vol"};
            case FINI -> new String[] {"accueil", "accueil", "fete", "repos_en_vol"};
            default -> new String[] {"repos_en_vol", "repos_en_vol", "repos_en_vol", "accueil"};
        };
    }

    private String tirer(String[] choix) {
        return choix[alea.nextInt(choix.length)];
    }

    void evenement(Phase p) {
        prevue = p;
        retard = alea.nextInt(p == Phase.MANQUE ? 30 : 16);
    }

    /** Vient d'être fabriqué. */
    void naitre() {
        passer("accueil", null);
        reaction = 70;
        muet = 40;
    }

    private void passer(String nouvelle, @Nullable Equipe equipe) {
        if (nouvelle.equals(anim)) return;
        String ancienne = anim;
        animAvant = anim;
        figeAvant = depuis;
        anim = nouvelle;
        depuis = 0;
        if (equipe == null) return;
        switch (nouvelle) {
            case "vol" -> { if (!ancienne.equals("soudure")) equipe.parler(this, "vole", false); }
            case "soudure" -> { if (alea.nextInt(8) == 0) equipe.parler(this, "concentre", false); }
            case "repos_en_vol" -> { if (alea.nextInt(3) == 0) equipe.parler(this, "neutre", false); }
            case "panique" -> equipe.parler(this, "panique", true);
            case "fete" -> equipe.parler(this, "fier", true);
            case "accueil" -> equipe.parler(this, "content", false);
            case "surprise" -> equipe.parler(this, "surpris", false);
            case "sommeil" -> equipe.parler(this, "dort", false);
            default -> equipe.parler(this, nouvelle, false);
        }
    }

    boolean peutParler() {
        return muet == 0;
    }

    void aParle() {
        muet = alea.nextInt(50, 90);
    }

    /** Un bloc terminé : parfois, il en est content. Ou pas. */
    void blocFini() {
        int n = alea.nextInt(24);
        visageAuTravail = n == 0 ? "fier" : n == 1 ? "content" : n == 2 ? "colere" : n == 3 ? "neutre" : n < 9 ? null : visageAuTravail;
    }

    /** cible : le bloc à souder ; poste : où se tenir pour le faire ; joueur : les yeux à regarder. */
    void tick(Equipe equipe, Phase phase, @Nullable Vec3 cible, @Nullable Vec3 poste, Vec3 socle, float face, @Nullable Vec3 joueur) {
        avant = pos;
        lacetAvant = lacet;
        tangageAvant = tangage;
        heliceAvant = helice;
        depuis++;
        if (muet > 0) muet--;
        Vec3 but = poste != null ? poste : socle;
        Vec3 reste = but.subtract(pos);
        double loin = reste.length();
        boolean voyage = loin > (anim.equals("vol") ? 0.7 : 3);
        // un petit arc pour les longs trajets
        if (loin > 3) reste = reste.add(0, Math.min(3, Math.hypot(reste.x, reste.z) * 0.25), 0);
        double pas = Math.min(loin, Mth.clamp(loin * 0.3, 0.03, VITESSE_MAX));
        if (loin > 1e-3) pos = pos.add(reste.normalize().scale(pas));
        soude = cible != null && loin < 1.6;

        humeur(equipe, phase, cible != null, voyage || loin > 1.2 && cible == null, joueur);

        // regard : le bloc, la route, le joueur, ou droit devant
        Vec3 vers = cible != null && !voyage ? cible.subtract(pos.add(0, 0.4, 0)) : voyage ? reste : anim.equals("sommeil") || anim.equals("panne") || joueur == null ? null : joueur.subtract(pos.add(0, 0.45, 0));
        float voulu = face, incline = 0;
        if (vers != null && Math.hypot(vers.x, vers.z) > 0.15) {
            voulu = (float) Math.toDegrees(Math.atan2(-vers.x, -vers.z));
            if (!voyage) incline = Mth.clamp((float) Math.toDegrees(Math.atan2(vers.y, Math.hypot(vers.x, vers.z))), -25, 25);
        }
        lacet += Mth.wrapDegrees(voulu - lacet) * 0.22F;
        tangage += (incline - tangage) * 0.2F;
        helice += Animations.de(anim).helice * 18;
    }

    private void humeur(Equipe equipe, Phase phase, boolean travaille, boolean voyage, @Nullable Vec3 joueur) {
        if (retard > 0) retard--;
        if (travaille && prevue == Phase.IMPRESSION) prevue = null;
        if (retard == 0 && prevue != null && !voyage && !travaille) {      // la fête et la panique attendent d'être rentré
            String[] choix = surLeCoup(prevue);
            if (choix.length > 0) {
                passer(tirer(choix), equipe);
                reaction = switch (prevue) { case FINI -> alea.nextInt(110, 170); case MANQUE -> alea.nextInt(60, 130); case IMPRESSION -> alea.nextInt(8, 20); default -> alea.nextInt(35, 70); };
            }
            prevue = null;
            fond = 0;
        }
        if (voyage || travaille) {
            passer(voyage ? "vol" : "soudure", equipe);
            reaction = 0;
            return;
        }
        if (reaction > 0) { reaction--; return; }
        boolean calme = phase == Phase.VIDE || phase == Phase.PRET || phase == Phase.REFUS || phase == Phase.SUITE;
        if (calme) {
            if (joueur == null) {
                if (anim.equals("sommeil")) { if (alea.nextInt(500) == 0) equipe.parler(this, "dort", false); return; }
                if (--ennui <= 0) { passer("sommeil", equipe); return; }
            } else {
                ennui = alea.nextInt(100, 400);
                if (anim.equals("sommeil")) {       // réveillé par le joueur, chacun à son rythme
                    if (alea.nextInt(18) != 0) return;
                    passer(alea.nextInt(3) == 0 ? "surprise" : "accueil", equipe);
                    reaction = alea.nextInt(24, 60);
                    fond = 0;
                    return;
                }
            }
        }
        if (--fond > 0) return;
        fond = alea.nextInt(80, 240);
        String[] choix = ensuite(phase);
        passer(tirer(choix), equipe);
    }

    void teleporter(Vec3 ou) {
        pos = avant = ou;
    }

    // ================= pour le dessin =================
    Pose pose(float partiel) {
        Pose p = Animations.de(anim).pose(robot.type(), (depuis + partiel) / 20);
        float k = (depuis + partiel) / FONDU;
        return k >= 1 ? p : Animations.de(animAvant).pose(robot.type(), figeAvant / 20F).vers(p, k * k * (3 - 2 * k));
    }

    String visage() {
        Animation a = Animations.de(anim);
        return visageAuTravail != null && anim.equals("soudure") ? visageAuTravail : a.visage;
    }

    Vec3 ou(float partiel) {
        return avant.lerp(pos, partiel);
    }

    static double regard() {
        return REGARD;
    }
}
