package fr.scaddons.horizon.client;

import fr.scaddons.horizon.Horizon;
import java.util.List;
import org.lwjgl.opengl.GL20C;

/**
 * Distant Horizons remplace les pixels de Minecraft trop loin par son paysage. On lui fait sauter ceux qui sont dans la boîte
 * d'un vaisseau : la coque reste entière à n'importe quelle taille, et le fondu du paysage ne bouge pas d'un pixel.
 * Seulement avec son rendu OpenGL (celui utilisé avec Iris) ; sinon FonduDH repousse la distance.
 */
public final class MasqueDH {
    private static final String FONDU = "float fadeStep = smoothstep(uStartFadeBlockDistance, uEndFadeBlockDistance, mcFragmentDistance);";
    /** La matrice « Mc » de DH n'a pas la rotation de la caméra (distance juste, direction relative à l'écran) : direction prise dans la sienne. */
    private static final String FONCTION = """
        uniform int uScNombre;
        uniform vec4 uScCentre[16];
        uniform vec4 uScDemi[16];
        uniform vec4 uScRotation[16];
        bool scVaisseau(vec3 p)
        {
            for (int i = 0; i < uScNombre; i++)
            {
                vec3 d = p - uScCentre[i].xyz;
                vec4 q = uScRotation[i];
                vec3 t = 2.0 * cross(d, q.xyz);
                vec3 v = d + q.w * t + cross(t, q.xyz);
                if (all(lessThanEqual(abs(v), uScDemi[i].xyz))) return true;
            }
            return false;
        }
        """;
    private static boolean source;
    private static int programme = -1, envoyes = -1, uNombre = -1, uCentre, uDemi, uRotation;
    /** Vaisseaux protégés à la dernière image (mesures). */
    public static int proteges;

    private MasqueDH() { }

    /** Code du fondu de DH, complété. Texte inattendu (autre version de DH) : rendu tel quel. */
    public static String completer(String chemin, String code) {
        if (!chemin.endsWith("fade/gl/vanilla_fade.frag")) return code;
        int main = code.indexOf("void main()");
        source = main > 0 && code.contains(FONDU);
        programme = -1;
        if (!source) {
            Horizon.LOG.warn("Fondu de Distant Horizons inconnu : vaisseaux protégés par la distance seulement");
            return code;
        }
        return code.substring(0, main) + FONCTION + code.substring(main).replace(FONDU, FONDU + "\n        if (uScNombre > 0 && scVaisseau(normalize(calcViewPosition(0.5, uDhInvMvmProj)) * mcFragmentDistance)) fadeStep = 0.0;");
    }

    static boolean pret() {
        return source && FonduDH.actif;
    }

    /** Programme du fondu lié : envoie les boîtes de cette image. */
    public static void envoyer() {
        if (!source) return;
        if (programme < 0) {   // demandé une seule fois par programme : relire l'état d'OpenGL à chaque image fait attendre la carte graphique
            int id = programme = GL20C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
            envoyes = -1;
            uNombre = GL20C.glGetUniformLocation(id, "uScNombre");
            uCentre = GL20C.glGetUniformLocation(id, "uScCentre");
            uDemi = GL20C.glGetUniformLocation(id, "uScDemi");
            uRotation = GL20C.glGetUniformLocation(id, "uScRotation");
        }
        if (uNombre < 0) return;
        List<Boites.Boite> l = FonduDH.actif ? Boites.auDela(FonduDH.applique) : List.of();
        proteges = l.size();
        if (l.size() != envoyes) GL20C.glUniform1i(uNombre, envoyes = l.size());
        if (l.isEmpty()) return;
        float[] c = new float[l.size() * 4], d = new float[c.length], q = new float[c.length];
        for (int i = 0; i < l.size(); i++) {
            Boites.Boite b = l.get(i);
            int o = i * 4;
            c[o] = b.x();
            c[o + 1] = b.y();
            c[o + 2] = b.z();
            d[o] = b.dx();
            d[o + 1] = b.dy();
            d[o + 2] = b.dz();
            q[o] = b.q().x;
            q[o + 1] = b.q().y;
            q[o + 2] = b.q().z;
            q[o + 3] = b.q().w;
        }
        GL20C.glUniform4fv(uCentre, c);
        GL20C.glUniform4fv(uDemi, d);
        GL20C.glUniform4fv(uRotation, q);
    }
}
