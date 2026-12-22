package fr.scaddons.peinture.client;

import fr.scaddons.peinture.Materiau;
import fr.scaddons.peinture.Painter;
import fr.scaddons.peinture.Peinture;
import fr.scaddons.socle.client.ChoixModele;
import fr.scaddons.socle.client.SocleClient;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.model.FabricBlockStateModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Modèle d'un bloc qui se peint. Matériau standard : modèle d'origine de SpaceCraft, faces teintables (index 0).
 * Autre matériau : mêmes faces, nos textures. Une texture couvre 2x2 blocs et se projette selon la POSITION du bloc,
 * donc le motif continue d'un bloc à l'autre, pentes comprises. 8 variantes (parité x, y, z) calculées au 1er besoin.
 * Textures connectées (Raccord) : une face qui couvre tout le bloc prend chaque quart dans la texture au bon bord ;
 * une face coupée (triangle, moitié…) garde le fond continu et reçoit une bande de bord le long de ses arêtes libres.
 * Au sol : emitQuads (Fabric, Sodium) ; sur un vaisseau : le Core appelle choisir() pendant le maillage.
 */
final class PeintModel implements BlockStateModel, FabricBlockStateModel, ChoixModele {
    private static final Direction[] DIRS = Direction.values();
    /** Masque d'une face qui ne se voit pas : rien à dessiner. */
    private static final int CACHEE = -1;
    private static final Style VITRE = new Style("window_tinted", false, 0, 4, true);
    private static final Style[] STYLES = new Style[Materiau.values().length];

    static {
        for (Materiau m : Materiau.values()) if (m != Materiau.STANDARD) STYLES[m.ordinal()] = Style.de(m);
    }

    /**
     * Ce qui habille les faces. chemin : texture (block/...) ; bande : largeur du bord, en 32es de bloc ;
     * seul : un bloc isolé prend lui aussi la texture connectée (sinon, celle de toujours).
     */
    private record Style(String chemin, boolean dessus, int lueur, int bande, boolean seul) {
        static Style de(Materiau m) {
            int bande = switch (m) {
                case ANODISE -> 5;
                case NEON -> 9;
                default -> 1;
            };
            return new Style("materiau/" + m.id, m.dessus, m.lueur, bande, m == Materiau.NEON);
        }
    }

    private final BlockStateModel origine;
    private final Fixe standard;
    /** null : bloc sans matériaux (vitre, bloc en construction ou abîmé). */
    private final AtomicReferenceArray<Fixe> finitions;
    /** Une de nos vitres, terminée : 8 parités, sinon null. */
    private final AtomicReferenceArray<Fixe> vitres;

    PeintModel(BlockStateModel origine, boolean materiaux, boolean vitre) {
        this.origine = origine;
        this.standard = new Fixe(origine, null, 0);
        this.finitions = materiaux ? new AtomicReferenceArray<>(Materiau.values().length * 8) : null;
        this.vitres = vitre ? new AtomicReferenceArray<>(8) : null;
    }

    @Override
    public BlockStateModel choisir(int marques) {
        return choisir(marques, BlockPos.ZERO);
    }

    @Override
    public BlockStateModel choisir(int marques, BlockPos pos) {
        Materiau m = finitions == null ? Materiau.STANDARD : Peinture.materiau(marques);
        return m == Materiau.STANDARD ? standard : variante(finitions, m.ordinal() * 8, STYLES[m.ordinal()], pos);
    }

    private Fixe variante(AtomicReferenceArray<Fixe> cache, int debut, Style s, BlockPos pos) {
        int parite = pos.getX() & 1 | (pos.getY() & 1) << 1 | (pos.getZ() & 1) << 2;
        Fixe f = cache.get(debut + parite);
        if (f == null) cache.set(debut + parite, f = new Fixe(origine, s, parite));
        return f;
    }

    /** Vaisseau : le Core (0.5.0) donne la vue où lire les voisins. */
    @Override
    public BlockStateModel choisir(int marques, BlockAndTintGetter vue, BlockPos posVue, BlockPos posLocale, BlockState etat) {
        return connecter(vue, posVue, etat, marques, posLocale, d -> false);
    }

    /**
     * Même choix, bords fondus avec les voisins peints pareil (Raccord). vue / pos : là où lire les voisins ;
     * local : position qui cale le motif (la même au sol, locale sur un vaisseau).
     */
    BlockStateModel connecter(BlockAndTintGetter vue, BlockPos pos, BlockState state, int marques, BlockPos local, Predicate<Direction> cullTest) {
        BlockStateModel base = Palette.connectees && vitres != null ? variante(vitres, 0, VITRE, local) : choisir(marques, local);
        if (!Palette.connectees || !(base instanceof Fixe f) || f.style == null) return base;
        Profil profil = Profil.de(state);
        if (profil.faces.length == 0 || !f.connectable()) return vitres != null ? standard : base;
        int[] masques = new int[profil.faces.length];
        int union = 0;
        Raccord.Voisinage v = Raccord.Voisinage.de(vue, pos, state, marques);
        for (Profil.Face face : profil.faces) {
            if (face.bord != null && cullTest.test(face.bord) || v.cachee(face)) masques[face.numero] = CACHEE;
            else union |= masques[face.numero] = v.masque(face);
        }
        v.rendre();
        return union == 0 && profil.plein && !f.style.seul ? f : new Connecte(f, profil, masques);
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter getter, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cullTest) {
        BlockStateModel m = finitions == null && vitres == null ? standard : connecter(getter, pos, state, SocleClient.marques(getter, pos), pos, cullTest);
        ((FabricBlockStateModel) (Object) m).emitQuads(emitter, getter, pos, state, random, cullTest);
    }

    @Override
    public Object createGeometryKey(BlockAndTintGetter getter, BlockPos pos, BlockState state, RandomSource random) {
        return finitions == null && vitres == null ? this : null; // dépend de la position : jamais mis en cache
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
        standard.collectParts(random, parts);
    }

    @Override
    public Material.Baked particleMaterial() {
        return origine.particleMaterial();
    }

    @Override
    public int materialFlags() {
        return origine.materialFlags();
    }

    /** Une finition à une parité donnée (style null = standard). Les faces sont calculées une fois, au premier rendu. */
    private static final class Fixe implements BlockStateModel {
        private final BlockStateModel origine;
        private final Style style;
        private final int parite;
        private volatile List<BlockStateModelPart> parts;
        private volatile boolean connectable;

        Fixe(BlockStateModel origine, Style style, int parite) {
            this.origine = origine;
            this.style = style;
            this.parite = parite;
        }

        @Override
        public void collectParts(RandomSource random, List<BlockStateModelPart> out) {
            out.addAll(parties(random));
        }

        /** Ce style a des bords qui se fondent (il a ses textures « _c »). */
        boolean connectable() {
            parties(null);
            return connectable;
        }

        List<BlockStateModelPart> parties(RandomSource random) {
            List<BlockStateModelPart> p = parts;
            if (p == null) {
                List<BlockStateModelPart> brut = new ArrayList<>(2);
                origine.collectParts(random == null ? RandomSource.create(0) : random, brut); // les blocs peignables n'ont pas de variante au hasard
                p = brut.stream().<BlockStateModelPart>map(b -> new Partie(b, style, parite)).toList();
                connectable = p.stream().anyMatch(b -> b instanceof Partie x && x.connectable);
                parts = p;
            }
            return p;
        }

        @Override
        public Material.Baked particleMaterial() {
            return origine.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return origine.materialFlags();
        }
    }

    /** Un bloc et ses bords : ne vit que le temps d'un maillage, ses faces viennent du cache des Partie. */
    private record Connecte(Fixe fixe, Profil profil, int[] masques) implements BlockStateModel {
        @Override
        public void collectParts(RandomSource random, List<BlockStateModelPart> out) {
            for (BlockStateModelPart p : fixe.parties(random)) out.add(p instanceof Partie x ? new PartieConnectee(x, profil, masques) : p);
        }

        @Override
        public Material.Baked particleMaterial() {
            return fixe.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return fixe.materialFlags();
        }
    }

    private record PartieConnectee(Partie partie, Profil profil, int[] masques) implements BlockStateModelPart {
        @Override
        public List<BakedQuad> getQuads(Direction d) {
            if (profil.plein) return d == null ? partie.getQuads(null) : face(profil.faces[d.ordinal()]);
            List<BakedQuad> premier = null, tout = null;
            for (Profil.Face f : profil.faces) { // une forme peut avoir plusieurs faces en biais
                if (f.bord != d) continue;
                List<BakedQuad> q = face(f);
                if (premier == null) premier = q;
                else {
                    if (tout == null) tout = new ArrayList<>(premier);
                    tout.addAll(q);
                }
            }
            return tout != null ? tout : premier != null ? premier : List.of();
        }

        private List<BakedQuad> face(Profil.Face f) {
            int m = masques[f.numero];
            if (m == CACHEE) return List.of();
            return m == 0 && profil.plein && !partie.style.seul ? partie.getQuads(f.bord) : partie.connectees(f, m);
        }

        @Override
        public boolean useAmbientOcclusion() {
            return partie.useAmbientOcclusion();
        }

        @Override
        public Material.Baked particleMaterial() {
            return partie.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return partie.materialFlags();
        }
    }

    private static final class Partie implements BlockStateModelPart {
        private final BlockStateModelPart origine;
        @SuppressWarnings("unchecked")
        private final List<BakedQuad>[] faces = new List[DIRS.length + 1];

        private final Style style;
        private final int parite;
        final boolean connectable;
        /** face et masque -> quads déjà découpés. */
        private final ConcurrentHashMap<Long, List<BakedQuad>> raccords = new ConcurrentHashMap<>();

        Partie(BlockStateModelPart origine, Style style, int parite) {
            this.origine = origine;
            this.style = style;
            this.parite = parite;
            TextureAtlasSprite c = null;
            for (int i = 0; i <= DIRS.length; i++) {
                List<BakedQuad> out = new ArrayList<>();
                for (BakedQuad q : origine.getQuads(i < DIRS.length ? DIRS[i] : null)) {
                    if (c == null && style != null) c = sprite(q.materialInfo().sprite(), style.chemin + Raccord.RIEN);
                    ajouter(out, q);
                }
                faces[i] = List.copyOf(out);
            }
            connectable = c != null;
        }

        /** Déjà teinté, ou repère interne de SpaceCraft (9 = rotor) : on n'y touche pas. La vitre pleine est à nous (index 0). */
        private boolean intouchable(BakedQuad q) {
            int t = q.materialInfo().tintIndex();
            return t != -1 && !(style == VITRE && t == 0);
        }

        List<BakedQuad> connectees(Profil.Face f, int masque) {
            Long cle = (long) f.numero << 32 | masque;
            List<BakedQuad> r = raccords.get(cle);
            if (r != null) return r;
            List<BakedQuad> out = new ArrayList<>();
            BakedQuad modele = null;
            for (BakedQuad q : origine.getQuads(f.bord)) {
                Vector3f n = normale(q);
                if (Math.abs(n.x - f.n[0]) + Math.abs(n.y - f.n[1]) + Math.abs(n.z - f.n[2]) > 1e-2) continue; // une autre face du bloc
                if (intouchable(q)) out.add(q);
                else if (f.carre) decouper(out, q, f, Raccord.quarts(f, masque));
                else {
                    poser(out, q, Raccord.RIEN);
                    modele = q;
                }
            }
            if (modele != null) border(out, modele, f, masque);
            r = List.copyOf(out);
            raccords.put(cle, r);
            return r;
        }

        /** La face entière avec la texture de ses bords ; sinon (angle rentrant, bord à moitié) un quad par zone : des moitiés, sinon des quarts. */
        private void decouper(List<BakedQuad> out, BakedQuad q, Profil.Face f, String[] t) {
            String entier = Raccord.entier(t);
            if (entier != null && sprite(q.materialInfo().sprite(), style.chemin + entier) != null) {
                poser(out, q, entier);
                return;
            }
            String a = t[0], b = t[1], c = t[2], e = t[3];
            if (a.equals(b) && c.equals(e)) {
                if (a.equals(c)) poser(out, q, a);
                else {
                    poser(out, morceau(q, f, 0, 1, 0, .5f), a);
                    poser(out, morceau(q, f, 0, 1, .5f, 1), c);
                }
            } else if (a.equals(c) && b.equals(e)) {
                poser(out, morceau(q, f, 0, .5f, 0, 1), a);
                poser(out, morceau(q, f, .5f, 1, 0, 1), b);
            } else {
                poser(out, morceau(q, f, 0, .5f, 0, .5f), a);
                poser(out, morceau(q, f, .5f, 1, 0, .5f), b);
                poser(out, morceau(q, f, 0, .5f, .5f, 1), c);
                poser(out, morceau(q, f, .5f, 1, .5f, 1), e);
            }
        }

        private void poser(List<BakedQuad> out, BakedQuad q, String bord) {
            BakedQuad.MaterialInfo i = q.materialInfo();
            TextureAtlasSprite s = sprite(i.sprite(), style.chemin + bord);
            if (s == null) {
                ajouter(out, q);
                return;
            }
            out.add(copie(q, s, projeter(q, s, parite, bord), teinte(i, s)));
            TextureAtlasSprite r = dessus(i, bord); // absent : rien à poser ici
            if (r != null) out.add(copie(decoller(q, 0.002f), r, projeter(q, r, parite, bord), sansTeinte(i, r)));
        }

        private TextureAtlasSprite dessus(BakedQuad.MaterialInfo i, String bord) {
            return style.dessus ? sprite(i.sprite(), style.chemin + bord + "_r") : null;
        }

        private BakedQuad.MaterialInfo teinte(BakedQuad.MaterialInfo i, TextureAtlasSprite s) {
            return new BakedQuad.MaterialInfo(s, i.layer(), i.itemRenderType(), 0, i.shade(), Math.max(i.lightEmission(), style.lueur));
        }

        private BakedQuad.MaterialInfo sansTeinte(BakedQuad.MaterialInfo i, TextureAtlasSprite s) {
            return new BakedQuad.MaterialInfo(s, ChunkSectionLayer.CUTOUT, i.itemRenderType(), -1, i.shade(), Math.max(i.lightEmission(), style.lueur));
        }

        /** Partie d'une face qui couvre tout le bloc, bornes dans le sens de la texture. Marche aussi sur une pente. */
        private static BakedQuad morceau(BakedQuad q, Profil.Face f, float u0, float u1, float v0, float v1) {
            Profil.Projection t = f.projection;
            int axeW = 3 - t.axeU() - t.axeV();
            Vector3fc[] p = new Vector3fc[4];
            for (int i = 0; i < 4; i++) {
                Vector3f x = new Vector3f(q.position(i));
                borner(x, t.axeU(), t.su(), u0, u1);
                borner(x, t.axeV(), t.sv(), v0, v1);
                x.setComponent(axeW, (float) ((f.plan - f.n[t.axeU()] * x.get(t.axeU()) - f.n[t.axeV()] * x.get(t.axeV())) / f.n[axeW]));
                p[i] = x;
            }
            return new BakedQuad(p[0], p[1], p[2], p[3], q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(), q.direction(), q.materialInfo());
        }

        private static void borner(Vector3f x, int axe, int sens, float a, float b) {
            float bas = sens > 0 ? a : 1 - b, haut = sens > 0 ? b : 1 - a;
            x.setComponent(axe, x.get(axe) < .5f ? bas : haut);
        }

        /** Bandes de bord d'une face coupée, prises dans la texture « _cv » (u = distance au bord) et coupées en onglet aux angles. */
        private void border(List<BakedQuad> out, BakedQuad q, Profil.Face f, int masque) {
            BakedQuad.MaterialInfo i = q.materialInfo();
            TextureAtlasSprite s = sprite(i.sprite(), style.chemin + Raccord.COTE), r = dessus(i, Raccord.COTE);
            if (s == null) return;
            if (r != null && r == dessus(i, Raccord.RIEN)) r = null; // même dessus partout : celui de la face passe déjà par-dessus la bande
            int k = f.sommets.length;
            double[][] sens = new double[k][];
            double[] longueur = new double[k];
            for (int e = 0; e < k; e++) {
                double[] a = f.sommets[e], b = f.sommets[(e + 1) % k];
                sens[e] = new double[] {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
                longueur[e] = Math.sqrt(Profil.dot(sens[e], sens[e]));
                for (int x = 0; x < 3; x++) sens[e][x] /= longueur[e];
            }

            double large = style.bande / 32.;
            for (int e = 0; e < k; e++) { // petite face : les bandes ne doivent pas se croiser
                double c = onglet(f, sens, masque, e, false) + onglet(f, sens, masque, e, true);
                if (libre(masque, e * 2) && libre(masque, e * 2 + 1) && c > 0) large = Math.min(large, longueur[e] / c * .98);
            }
            for (int e = 0; e < k; e++) {
                boolean l0 = libre(masque, e * 2), l1 = libre(masque, e * 2 + 1);
                if (!l0 && !l1) continue;
                double t0 = l0 ? 0 : longueur[e] / 2, t1 = l1 ? longueur[e] : longueur[e] / 2;
                double c0 = l0 ? onglet(f, sens, masque, e, false) : 0, c1 = l1 ? onglet(f, sens, masque, e, true) : 0;
                double[] o = f.dehors[e];
                double du = f.projection.su() * o[f.projection.axeU()], dv = f.projection.sv() * o[f.projection.axeV()];
                boolean clair = dv < -.01 || dv < .01 && du < 0; // arête claire en haut et à gauche, sombre en bas et à droite
                double[][] coin = {{t0, 0}, {t1, 0}, {t1 - c1 * large, large}, {t0 + c0 * large, large}};
                Vector3f[] p = new Vector3f[4];
                long[] uv = new long[4], uvr = new long[4];
                for (int j = 0; j < 4; j++) {
                    double t = coin[j][0], d = coin[j][1];
                    p[j] = new Vector3f();
                    for (int x = 0; x < 3; x++) p[j].setComponent(x, (float) (f.sommets[e][x] + sens[e][x] * t - o[x] * d + f.n[x] * .001));
                    float u = (float) (clair ? d : 1 - d) / 2, v = (float) t / 2;
                    uv[j] = uv(s, u, v);
                    if (r != null) uvr[j] = uv(r, u, v);
                }
                BakedQuad b = new BakedQuad(p[0], p[1], p[2], p[3], 0, 0, 0, 0, q.direction(), i);
                out.add(copie(b, s, uv, teinte(i, s)));
                if (r != null) out.add(copie(decoller(b, 0.002f), r, uvr, sansTeinte(i, r)));
            }
            // angle rentrant : le petit retour du cadre, dans la texture « _ci »
            for (int v = 0; v < k; v++) {
                int avant = (v + k - 1) % k;
                if (f.coins[v] == null || (masque >> Profil.COINS + v & 1) != 0 || libre(masque, avant * 2 + 1) || libre(masque, v * 2)) continue;
                Vector3f[] p = new Vector3f[4];
                for (int j = 0; j < 4; j++) {
                    double a = j == 1 || j == 2 ? large : 0, b = j >= 2 ? large : 0;
                    p[j] = new Vector3f();
                    for (int x = 0; x < 3; x++) p[j].setComponent(x, (float) (f.sommets[v][x] + sens[v][x] * a - sens[avant][x] * b + f.n[x] * .001));
                }
                poser(out, new BakedQuad(p[0], p[1], p[2], p[3], 0, 0, 0, 0, q.direction(), i), Raccord.CREUX);
            }
        }

        private static boolean libre(int masque, int bit) {
            return (masque >> bit & 1) == 0;
        }

        /** Recul du bout d'une bande par unité de largeur : onglet si l'arête voisine est libre, sinon le long de cette arête. */
        private static double onglet(Profil.Face f, double[][] sens, int masque, int e, boolean fin) {
            if ((masque >> Profil.SUITES + e * 2 + (fin ? 1 : 0) & 1) != 0) return 0; // elle continue tout droit dans le bloc d'à côté
            int k = sens.length, v = fin ? (e + 1) % k : (e + k - 1) % k;
            boolean libre = libre(masque, fin ? v * 2 : v * 2 + 1);
            double cos = -Profil.dot(sens[e], sens[v]), sin = Math.sqrt(Math.max(1e-6, 1 - cos * cos)); // angle intérieur du sommet
            return libre ? (1 + cos) / sin : cos / sin;
        }

        private void ajouter(List<BakedQuad> out, BakedQuad q) {
            BakedQuad.MaterialInfo i = q.materialInfo();
            if (i.tintIndex() != -1) {
                out.add(q);
                return;
            }
            TextureAtlasSprite base = style == null ? null : sprite(i.sprite(), style.chemin);
            if (base == null) {
                out.add(copie(q, i.sprite(), new long[] {q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3()},
                        new BakedQuad.MaterialInfo(i.sprite(), i.layer(), i.itemRenderType(), 0, i.shade(), i.lightEmission())));
                return;
            }
            out.add(copie(q, base, projeter(q, base, parite, ""), teinte(i, base)));
            TextureAtlasSprite dessus = dessus(i, "");
            if (dessus != null) out.add(copie(decoller(q, 0.002f), dessus, projeter(q, dessus, parite, ""), sansTeinte(i, dessus)));
        }

        private static BakedQuad copie(BakedQuad q, TextureAtlasSprite s, long[] uv, BakedQuad.MaterialInfo i) {
            return new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(), uv[0], uv[1], uv[2], uv[3], q.direction(), i);
        }

        private static Vector3f normale(BakedQuad q) {
            Vector3f n = new Vector3f();
            for (int i = 0; i < 4; i++) {
                Vector3fc c = q.position(i), d = q.position((i + 1) % 4);
                n.add((c.y() - d.y()) * (c.z() + d.z()), (c.z() - d.z()) * (c.x() + d.x()), (c.x() - d.x()) * (c.y() + d.y()));
            }
            return n.normalize();
        }

        /** Sur un vaisseau, SpaceCraft ne dessine pas les couches dans un ordre garanti : à plat, le dessus passerait dessous. */
        private static BakedQuad decoller(BakedQuad q, float distance) {
            Vector3f d = normale(q).mul(distance);
            return new BakedQuad(new Vector3f(q.position0()).add(d), new Vector3f(q.position1()).add(d), new Vector3f(q.position2()).add(d),
                    new Vector3f(q.position3()).add(d), q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(), q.direction(), q.materialInfo());
        }

        private static long uv(TextureAtlasSprite s, float u, float v) {
            return UVPair.pack(s.getU0() + u * (s.getU1() - s.getU0()), s.getV0() + v * (s.getV1() - s.getV0()));
        }

        /** Coordonnées dans la texture de 2 blocs, calées sur la position du bloc. */
        private static long[] projeter(BakedQuad q, TextureAtlasSprite s, int parite, String bord) {
            int cadre = Raccord.cadre(bord);
            float pu = 1f / s.contents().width(), pv = 1f / s.contents().height();
            Vector3f n = normale(q);
            Profil.Projection t = Profil.Projection.de(n.x, n.y, n.z);
            long[] uv = new long[4];
            for (int i = 0; i < 4; i++) {
                Vector3fc p = q.position(i);
                uv[i] = uv(s, Raccord.moitie(p.get(t.axeU()), t.su(), parite >> t.axeU() & 1, pu, cadre), Raccord.moitie(p.get(t.axeV()), t.sv(), parite >> t.axeV() & 1, pv, cadre >> 2));
            }
            return uv;
        }

        private static TextureAtlasSprite sprite(TextureAtlasSprite voisin, String nom) {
            try { // l'atlas est enregistré sous le chemin de sa texture (atlasLocation)
                if (!(Minecraft.getInstance().getTextureManager().getTexture(voisin.atlasLocation()) instanceof TextureAtlas atlas)) return null;
                TextureAtlasSprite t = exact(atlas, nom);
                if (t != null) return t;
                String gardee = Copies.gardee(nom);
                return gardee == null ? null : exact(atlas, gardee);
            } catch (RuntimeException e) {
                return null; // jamais de plantage du rendu : texture d'origine
            }
        }

        /** La texture de ce nom, ou null (l'atlas rend sinon sa texture « manquante »). */
        private static TextureAtlasSprite exact(TextureAtlas atlas, String nom) {
            Identifier id = Identifier.fromNamespaceAndPath(Painter.MOD_ID, "block/" + nom);
            TextureAtlasSprite t = atlas.getSprite(id);
            return t != null && id.equals(t.contents().name()) ? t : null;
        }

        @Override
        public List<BakedQuad> getQuads(Direction direction) {
            return faces[direction == null ? DIRS.length : direction.ordinal()];
        }

        @Override
        public boolean useAmbientOcclusion() {
            return origine.useAmbientOcclusion();
        }

        @Override
        public Material.Baked particleMaterial() {
            return origine.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return origine.materialFlags();
        }
    }
}
