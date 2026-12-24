package fr.scaddons.camera;

import fr.scaddons.camera.mixin.KeyMappingAccessor;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.util.function.BooleanSupplier;

/**
 * La 4e vue. Pour le jeu elle reste une vue « derrière » : seule la position finale de la caméra change.
 * La souris ne tourne jamais le joueur. Pour viser le centre de l'image, le regard de la caméra lui est prêté le temps d'un calcul
 * ou d'un envoi au serveur, puis rendu aussitôt : ses déplacements n'en savent rien.
 */
public final class VueLibre {
    private static final double DEGRES_PAR_PAS = 0.15; // une unité de souris du jeu
    private static final double TANGAGE_DEPART = 20.0;
    private static final double CRAN_ZOOM = 1.15;
    private static final double VITESSE_ZOOM = 14.0;
    /** Sans cette marge, la caméra touche le mur et montre ce qu'il y a derrière. */
    private static final double MARGE_MUR = 0.1;
    private static final double RECUL_MAX = 320.0;
    /** Après un clic, le serveur garde le regard de la caméra ce temps-là : des clics répétés partent sans attente. */
    private static final long TENUE_VISEE = 200_000_000L;
    private static final int REGARDS_RETENUS = 64;

    private static final Sujet sujet = new Sujet();
    private static final Repere repere = new Repere();
    private static final Quaterniond premierePersonne = new Quaterniond(), base = new Quaterniond(), image = new Quaterniond();
    private static final Vector3d avant = new Vector3d();

    private static boolean choisie;
    private static boolean aPlacer;
    private static Sujet.Genre genre = Sujet.Genre.MONDE;
    private static double distance;
    private static long derniereImage;
    private static boolean visee;
    private static long finVisee;
    /** Le dernier regard envoyé au serveur est celui de la caméra. */
    private static boolean serveurVise;
    /** Derniers regards de caméra envoyés : le serveur peut les renvoyer en replaçant le joueur. */
    private static final float[] lacetsEnvoyes = new float[REGARDS_RETENUS], tangagesEnvoyes = new float[REGARDS_RETENUS];
    private static int envois;

    private VueLibre() {
    }

    // ---------------------------------------------------------------- F5

    /** Vue suivante quand le joueur appuie sur F5. */
    public static CameraType suivante(CameraType actuelle, CameraType prevue) {
        if (choisie) {
            quitter();
            return actuelle == CameraType.THIRD_PERSON_BACK ? CameraType.FIRST_PERSON : prevue;
        }
        LocalPlayer joueur = Minecraft.getInstance().player;
        if (!Reglages.active || actuelle != CameraType.THIRD_PERSON_FRONT || joueur == null || joueur.isSpectator() || VuesDeportees.enCours()) return prevue;
        choisie = true;
        aPlacer = true;
        joueur.sendOverlayMessage(Component.translatable("message.sc_camera.entree", SpaceCraftCamera.toucheZoom().getTranslatedKeyMessage()));
        return CameraType.THIRD_PERSON_BACK;
    }

    static void quitter() {
        choisie = false;
        visee = false;
        serveurVise = false;
        envois = 0;
    }

    /** À la connexion : la vue choisie reste, mais elle repart derrière le joueur. */
    static void replacer() {
        aPlacer = true;
        visee = false;
        serveurVise = false;
        envois = 0;
    }

    public static boolean active() {
        if (!choisie || VuesDeportees.enCours()) return false; // caméra posée ou drone : la vue libre attend la fin
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) { // un autre mod a changé la vue
            quitter();
            return false;
        }
        LocalPlayer joueur = mc.player;
        return joueur != null && mc.getCameraEntity() == joueur && !joueur.isSpectator();
    }

    // ---------------------------------------------------------------- souris

    /** Vrai si la vue libre a pris le mouvement. */
    public static boolean souris(double x, double y) {
        if (!active()) return false;
        double pas = DEGRES_PAR_PAS * Reglages.sensibilite;
        repere.souris(x * pas, y * pas);
        return true;
    }

    public static boolean zoomTenu() {
        return SpaceCraftCamera.toucheZoom().isDown();
    }

    public static void molette(int crans) {
        double facteur = Math.pow(CRAN_ZOOM, -crans);
        if (genre == Sujet.Genre.VAISSEAU) {
            double normale = distanceVaisseau(1.0);
            Reglages.zoomVaisseau = distanceVaisseau(Reglages.zoomVaisseau * facteur) / normale;
        } else {
            Reglages.distance = Math.clamp(Reglages.distance * facteur, Reglages.DISTANCE_MIN, Reglages.DISTANCE_MAX);
        }
        Reglages.marquer();
    }

    // ---------------------------------------------------------------- joueur

    private static void lireSujet(LocalPlayer joueur, float partiel) {
        if (SpaceCraftCamera.SPACECRAFT && AvecSpaceCraft.lire(joueur, partiel, sujet)) return;
        sujet.genre = Sujet.Genre.MONDE;
        sujet.lacet = joueur.getYRot();
        sujet.tangage = joueur.getXRot();
    }

    /** Aux commandes d'un vaisseau, le clic va aux équipements du poste : il n'y a rien à viser. */
    private static boolean peutViser(LocalPlayer joueur) {
        return !aPlacer && !(SpaceCraftCamera.SPACECRAFT && AvecSpaceCraft.auPoste(joueur.getVehicle()));
    }

    /** L'hologramme d'un plan tenu en main (« Creatif SpaceCraft ») est placé par le serveur, d'après le regard qu'il connaît. */
    private static boolean planEnMain(LocalPlayer joueur) {
        return SpaceCraftCamera.SPACECRAFT && AvecSpaceCraft.plan(joueur.getMainHandItem());
    }

    private static boolean clic(Options o) {
        return appuyee(o.keyAttack) || appuyee(o.keyUse) || appuyee(o.keyPickItem);
    }

    private static boolean appuyee(KeyMapping touche) {
        return touche.isDown() || ((KeyMappingAccessor) touche).sc_camera$clics() > 0;
    }

    /**
     * Les actions d'un tick. Au premier clic elles attendent le tick suivant : le serveur connaît alors déjà le regard de la caméra.
     */
    public static void agir(Runnable actions) {
        LocalPlayer joueur = active() ? Minecraft.getInstance().player : null;
        if (joueur == null || !peutViser(joueur)) {
            visee = false;
            actions.run();
            return;
        }
        boolean avant = visee;
        if (clic(Minecraft.getInstance().options) || joueur.isUsingItem()) {
            visee = true;
            finVisee = System.nanoTime() + TENUE_VISEE;
        }
        if (!visee) actions.run();
        else if (avant || serveurVise) viser(actions);
    }

    /** L'envoi de la position au serveur, avec le regard de la caméra tant qu'une action vise le centre de l'image. */
    public static void envoyer(Runnable envoi) {
        LocalPlayer joueur = active() ? Minecraft.getInstance().player : null;
        if (joueur != null && !joueur.isUsingItem() && System.nanoTime() > finVisee) visee = false; // un écran ouvert arrête les actions
        serveurVise = joueur != null && peutViser(joueur) && (visee || planEnMain(joueur));
        if (!serveurVise) {
            envoi.run();
            return;
        }
        viser(() -> {
            lacetsEnvoyes[envois % REGARDS_RETENUS] = joueur.getYRot();
            tangagesEnvoyes[envois++ % REGARDS_RETENUS] = joueur.getXRot();
            envoi.run();
        });
    }

    /** Le serveur replace le joueur (retard, collision) avec le dernier regard reçu : si c'est celui de la caméra, le joueur garde le sien. */
    public static boolean replacement(Entity entite, BooleanSupplier suite) {
        float lacet = entite.getYRot(), tangage = entite.getXRot();
        boolean resultat = suite.getAsBoolean();
        if (entite != Minecraft.getInstance().player || !active()) return resultat;
        for (int i = Math.min(envois, REGARDS_RETENUS) - 1; i >= 0; i--) {
            if (Math.abs(Mth.wrapDegrees(lacetsEnvoyes[i] - entite.getYRot())) < 0.01F && Math.abs(tangagesEnvoyes[i] - entite.getXRot()) < 0.01F) {
                entite.setYRot(lacet);
                entite.setXRot(tangage);
                entite.yRotO = lacet;
                entite.xRotO = tangage;
                break;
            }
        }
        return resultat;
    }

    /** Avant chaque image. */
    public static void avantImage() {
        long t = System.nanoTime();
        double dt = Math.clamp((t - derniereImage) * 1e-9, 0.0, 0.1);
        derniereImage = t;
        Zoom.avancer(dt);
        if (active() && !aPlacer) repere.avancer(dt);
    }

    /** Pendant {@code calcul}, le joueur regarde ce que montre le centre de l'image ; son propre regard lui est rendu ensuite. */
    public static void viser(Runnable calcul) {
        LocalPlayer j = active() ? Minecraft.getInstance().player : null;
        if (j == null || !peutViser(j)) {
            calcul.run();
            return;
        }
        float y = j.getYRot(), yo = j.yRotO, x = j.getXRot(), xo = j.xRotO, t = j.yHeadRot, to = j.yHeadRotO;
        repere.orientation(image).transform(avant.set(0.0, 0.0, -1.0));
        float lacet = (float) Math.toDegrees(Math.atan2(-avant.x, avant.z));
        float tangage = (float) -Math.toDegrees(Math.asin(Math.clamp(avant.y, -1.0, 1.0)));
        j.setYRot(lacet);
        j.setXRot(tangage);
        j.yRotO = j.yHeadRot = j.yHeadRotO = lacet;
        j.xRotO = tangage;
        try {
            if (SpaceCraftCamera.SPACECRAFT) AvecSpaceCraft.viserABord(j, calcul);
            else calcul.run();
        } finally {
            j.setYRot(y);
            j.setXRot(x);
            j.yRotO = yo;
            j.xRotO = xo;
            j.yHeadRot = t;
            j.yHeadRotO = to;
        }
    }

    // ---------------------------------------------------------------- caméra

    /** Où mettre la caméra. */
    public interface Cible {
        void placer(Quaternionf rotation, float lacet, float tangage, Vec3 position);
    }

    /** Après le calcul du jeu : {@code oeil} et {@code vue} sont ceux de la 1re personne. */
    public static void placer(Level monde, Vec3 oeil, Quaternionf vue, float partiel, double dt, Cible cible) {
        if (!active()) return;
        LocalPlayer joueur = Minecraft.getInstance().player;
        lireSujet(joueur, partiel);
        sujet.base(premierePersonne.set(vue), base);
        boolean saut = aPlacer;
        if (saut) {
            aPlacer = false;
            premierePersonne.transform(avant.set(0.0, 0.0, -1.0));
            double lacet = sujet.genre == Sujet.Genre.VAISSEAU ? Math.toDegrees(Math.atan2(-avant.x, avant.z)) : sujet.lacet;
            repere.poser(base, Repere.angle(lacet), TANGAGE_DEPART);
        } else if (sujet.genre != genre) {
            repere.changer(base);
        } else {
            repere.suivre(base);
        }
        boolean change = sujet.genre != genre;
        genre = sujet.genre;

        boolean vaisseau = genre == Sujet.Genre.VAISSEAU;
        Vec3 centre = vaisseau ? new Vec3(sujet.x, sujet.y, sujet.z) : oeil;
        repere.orientation(image).transform(avant.set(0.0, 0.0, -1.0));
        double voulue = vaisseau ? distanceVaisseau(Reglages.zoomVaisseau) : distancePied(joueur);
        double permise = libre(monde, joueur, centre, voulue, vaisseau ? joueur.getVehicle() : null);
        distance = saut || change && vaisseau ? permise : Math.min(permise, distance + (permise - distance) * (1.0 - Math.exp(-dt * VITESSE_ZOOM)));

        double tangage = -Math.toDegrees(Math.asin(Math.clamp(avant.y, -1.0, 1.0)));
        double lacet = genre == Sujet.Genre.MONDE || vaisseau ? repere.lacet : Math.toDegrees(Math.atan2(-avant.x, avant.z));
        cible.placer(new Quaternionf((float) image.x, (float) image.y, (float) image.z, (float) image.w), (float) lacet, (float) tangage,
            centre.add(-avant.x * distance, -avant.y * distance, -avant.z * distance));
    }

    private static double distancePied(LocalPlayer joueur) {
        double echelle = joueur.getScale() * joueur.getAttributeValue(Attributes.CAMERA_DISTANCE);
        if (joueur.getVehicle() instanceof LivingEntity monture) {
            echelle = Math.max(echelle, monture.getScale() * monture.getAttributeValue(Attributes.CAMERA_DISTANCE));
        }
        return Reglages.distance * echelle / 4.0; // 4 = distance normale du jeu
    }

    /** De « collé à la coque » à cinq fois le vaisseau, sans dépasser le recul de SpaceCraft (320 blocs du centre). */
    private static double distanceVaisseau(double zoom) {
        double r = sujet.rayon;
        double min = Math.min(r + 1.5, RECUL_MAX);
        double entier = Math.clamp(2.2 * r + 2.0, 7.0, RECUL_MAX); // tout le vaisseau tient dans l'image, même en diagonale
        return Math.clamp(zoom * entier, min, Math.clamp(5.0 * r, 24.0, RECUL_MAX));
    }

    /** Distance possible sans traverser un bloc ni un autre vaisseau : huit rayons, comme la vue 3e personne du jeu. */
    private static double libre(Level monde, LocalPlayer joueur, Vec3 centre, double voulue, @Nullable Entity pilote) {
        double d = voulue;
        Vec3 recul = new Vec3(-avant.x, -avant.y, -avant.z);
        for (int i = 0; i < 8; i++) {
            Vec3 de = centre.add(((i & 1) * 2 - 1) * 0.1, ((i >> 1 & 1) * 2 - 1) * 0.1, ((i >> 2 & 1) * 2 - 1) * 0.1);
            double avance = de.subtract(centre).dot(recul); // le rayon part un peu devant ou derrière le centre
            Vec3 vers = de.add(recul.scale(d + MARGE_MUR - avance));
            HitResult bloc = monde.clip(new ClipContext(de, vers, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, joueur));
            if (bloc.getType() != HitResult.Type.MISS) d = Math.min(d, bloc.getLocation().subtract(centre).dot(recul) - MARGE_MUR);
            if (SpaceCraftCamera.SPACECRAFT) d = Math.min(d, AvecSpaceCraft.obstacle(monde, de, vers, pilote) + avance - MARGE_MUR);
        }
        return Math.max(d, 0.0);
    }

    /** Pour les essais : /sc_camera etat. */
    static String etat() {
        return (!active() ? "inactive" : String.format(java.util.Locale.ROOT, "%s lacet=%.1f tangage=%.1f distance=%.2f rayon=%.1f visee=%b corps=%.1f/%.1f",
            genre, repere.lacet, repere.tangage, distance, sujet.rayon, visee, Mth.wrapDegrees(sujet.lacet), sujet.tangage)) + " " + Zoom.etat();
    }
}
