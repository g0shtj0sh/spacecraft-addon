package fr.scaddons.peinture.client;

import fr.scaddons.peinture.Materiau;
import fr.scaddons.peinture.Painter;
import fr.scaddons.peinture.Peinture;
import fr.scaddons.socle.client.ChoixModele;
import fr.scaddons.socle.client.SocleClient;
import java.util.ArrayList;
import java.util.List;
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
 * Au sol : emitQuads (Fabric, Sodium) ; sur un vaisseau : le Core appelle choisir() pendant le maillage.
 */
final class PeintModel implements BlockStateModel, FabricBlockStateModel, ChoixModele {
    private static final Direction[] DIRS = Direction.values();

    private final BlockStateModel origine;
    private final Fixe standard;
    /** null : bloc sans matériaux (vitre, bloc en construction ou abîmé). */
    private final AtomicReferenceArray<Fixe> finitions;

    PeintModel(BlockStateModel origine, boolean materiaux) {
        this.origine = origine;
        this.standard = new Fixe(origine, null, 0);
        this.finitions = materiaux ? new AtomicReferenceArray<>(Materiau.values().length * 8) : null;
    }

    @Override
    public BlockStateModel choisir(int marques) {
        return choisir(marques, BlockPos.ZERO);
    }

    @Override
    public BlockStateModel choisir(int marques, BlockPos pos) {
        Materiau m = finitions == null ? Materiau.STANDARD : Peinture.materiau(marques);
        if (m == Materiau.STANDARD) return standard;
        int parite = pos.getX() & 1 | (pos.getY() & 1) << 1 | (pos.getZ() & 1) << 2, i = m.ordinal() * 8 + parite;
        Fixe f = finitions.get(i);
        if (f == null) finitions.set(i, f = new Fixe(origine, m, parite));
        return f;
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter getter, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cullTest) {
        BlockStateModel m = finitions == null ? standard : choisir(SocleClient.marques(getter, pos), pos);
        ((FabricBlockStateModel) (Object) m).emitQuads(emitter, getter, pos, state, random, cullTest);
    }

    @Override
    public Object createGeometryKey(BlockAndTintGetter getter, BlockPos pos, BlockState state, RandomSource random) {
        return finitions == null ? this : null; // dépend de la position : jamais mis en cache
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

    /** Une finition à une parité donnée (materiau null = standard). Les faces sont calculées une fois, au premier rendu. */
    private static final class Fixe implements BlockStateModel {
        private final BlockStateModel origine;
        private final Materiau materiau;
        private final int parite;
        private volatile List<BlockStateModelPart> parts;

        Fixe(BlockStateModel origine, Materiau materiau, int parite) {
            this.origine = origine;
            this.materiau = materiau;
            this.parite = parite;
        }

        @Override
        public void collectParts(RandomSource random, List<BlockStateModelPart> out) {
            List<BlockStateModelPart> p = parts;
            if (p == null) {
                List<BlockStateModelPart> brut = new ArrayList<>(2);
                origine.collectParts(random, brut); // les blocs peignables n'ont pas de variante au hasard
                p = brut.stream().<BlockStateModelPart>map(b -> new Partie(b, materiau, parite)).toList();
                parts = p;
            }
            out.addAll(p);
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

    private static final class Partie implements BlockStateModelPart {
        private final BlockStateModelPart origine;
        @SuppressWarnings("unchecked")
        private final List<BakedQuad>[] faces = new List[DIRS.length + 1];

        Partie(BlockStateModelPart origine, Materiau m, int parite) {
            this.origine = origine;
            for (int i = 0; i <= DIRS.length; i++) {
                List<BakedQuad> out = new ArrayList<>();
                for (BakedQuad q : origine.getQuads(i < DIRS.length ? DIRS[i] : null)) ajouter(out, q, m, parite);
                faces[i] = List.copyOf(out);
            }
        }

        private static void ajouter(List<BakedQuad> out, BakedQuad q, Materiau m, int parite) {
            BakedQuad.MaterialInfo i = q.materialInfo();
            if (i.tintIndex() != -1) { // déjà teinté, ou repère interne de SpaceCraft (9 = rotor) : on n'y touche pas
                out.add(q);
                return;
            }
            TextureAtlasSprite base = m == null ? null : sprite(i.sprite(), m.id);
            if (base == null) {
                out.add(copie(q, null, 0, new BakedQuad.MaterialInfo(i.sprite(), i.layer(), i.itemRenderType(), 0, i.shade(), i.lightEmission())));
                return;
            }
            out.add(copie(q, base, parite, new BakedQuad.MaterialInfo(base, i.layer(), i.itemRenderType(), 0, i.shade(), Math.max(i.lightEmission(), m.lueur))));
            TextureAtlasSprite dessus = m.dessus ? sprite(i.sprite(), m.id + "_r") : null;
            if (dessus != null) {
                out.add(copie(decoller(q), dessus, parite, new BakedQuad.MaterialInfo(dessus, ChunkSectionLayer.CUTOUT, i.itemRenderType(), -1, i.shade(), Math.max(i.lightEmission(), m.lueur))));
            }
        }

        private static BakedQuad copie(BakedQuad q, TextureAtlasSprite s, int parite, BakedQuad.MaterialInfo i) {
            long[] uv = s == null ? new long[] {q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3()} : projeter(q, s, parite);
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
        private static BakedQuad decoller(BakedQuad q) {
            Vector3f d = normale(q).mul(0.002f);
            return new BakedQuad(new Vector3f(q.position0()).add(d), new Vector3f(q.position1()).add(d), new Vector3f(q.position2()).add(d),
                    new Vector3f(q.position3()).add(d), q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(), q.direction(), q.materialInfo());
        }

        /** Projette la texture sur l'axe dominant de la face (les pentes à 45 degrés comme un mur). */
        private static long[] projeter(BakedQuad q, TextureAtlasSprite s, int parite) {
            Vector3f n = normale(q);
            float ax = Math.abs(n.x), ay = Math.abs(n.y), az = Math.abs(n.z);
            int axeU, axeV;
            float su, sv;
            if (ay > Math.max(ax, az) + 0.05f) { // dessus, dessous
                axeU = 0; su = 1;
                axeV = 2; sv = n.y > 0 ? 1 : -1;
            } else {
                boolean nordSud = az >= ax - 0.01f;
                axeU = nordSud ? 0 : 2; su = nordSud ? Math.signum(n.z) : -Math.signum(n.x);
                axeV = 1; sv = -1;
            }
            long[] uv = new long[4];
            for (int i = 0; i < 4; i++) {
                Vector3fc p = q.position(i);
                float u = moitie(p.get(axeU), su, parite >> axeU & 1), v = moitie(p.get(axeV), sv, parite >> axeV & 1);
                uv[i] = UVPair.pack(s.getU0() + u * (s.getU1() - s.getU0()), s.getV0() + v * (s.getV1() - s.getV0()));
            }
            return uv;
        }

        /** Coordonnée du bloc (0..1) ramenée dans sa moitié de la texture de 2 blocs. */
        private static float moitie(float c, float signe, int parite) {
            int cellule = (int) Math.floor(signe * (0.5f + parite));
            float v = (Math.floorMod(cellule, 2) + signe * (c + parite) - cellule) / 2f;
            return Math.clamp(v, 0f, 1f);
        }

        private static TextureAtlasSprite sprite(TextureAtlasSprite voisin, String nom) {
            Identifier id = Identifier.fromNamespaceAndPath(Painter.MOD_ID, "block/materiau/" + nom);
            try { // l'atlas est enregistré sous le chemin de sa texture (atlasLocation)
                if (!(Minecraft.getInstance().getTextureManager().getTexture(voisin.atlasLocation()) instanceof TextureAtlas atlas)) return null;
                TextureAtlasSprite t = atlas.getSprite(id);
                return t != null && id.equals(t.contents().name()) ? t : null;
            } catch (RuntimeException e) {
                return null; // jamais de plantage du rendu : texture d'origine
            }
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
