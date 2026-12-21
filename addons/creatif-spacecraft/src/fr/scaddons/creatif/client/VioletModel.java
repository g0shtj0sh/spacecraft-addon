package fr.scaddons.creatif.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

/**
 * Modèle VIOLET (bloc marqué créatif par le socle) : le modèle d'origine de SpaceCraft dont chaque face prend la version
 * violette de sa texture (sc_creatif:block/violet/<nom>, mêmes dimensions) quand elle existe.
 * Les UV sont recalés d'un sprite à l'autre dans l'atlas des blocs. Calculé une fois par partie, au 1er rendu
 * (l'atlas est alors prêt) ; le cache est vidé à chaque rechargement des modèles.
 */
public final class VioletModel implements BlockStateModel {
    static final Map<BlockStateModelPart, BlockStateModelPart> CACHE = new ConcurrentHashMap<>();
    private static final Map<TextureAtlasSprite, TextureAtlasSprite> SPRITES = new ConcurrentHashMap<>();

    public static void clear() {
        CACHE.clear();
        SPRITES.clear();
    }

    private final BlockStateModel wrapped;

    public VioletModel(BlockStateModel wrapped) {
        this.wrapped = wrapped;
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
        List<BlockStateModelPart> tmp = new ArrayList<>(2);
        wrapped.collectParts(random, tmp);
        for (BlockStateModelPart p : tmp) parts.add(CACHE.computeIfAbsent(p, Part::new));
    }

    @Override
    public Material.Baked particleMaterial() {
        return wrapped.particleMaterial();
    }

    @Override
    public int materialFlags() {
        return wrapped.materialFlags();
    }

    /** Sprite violet correspondant, ou le même sprite s'il n'y en a pas. */
    static TextureAtlasSprite violet(TextureAtlasSprite s) {
        return SPRITES.computeIfAbsent(s, VioletModel::find);
    }

    private static TextureAtlasSprite find(TextureAtlasSprite s) {
        Identifier name = s.contents().name();
        if (!"spacecraft".equals(name.getNamespace()) || !name.getPath().startsWith("block/")) return s;
        Identifier v = Identifier.fromNamespaceAndPath("sc_creatif", "block/violet/" + name.getPath().substring(6));
        try {
            // atlasLocation() = chemin de la texture de l'atlas (textures/atlas/blocks.png) : c'est sous ce nom
            // que le TextureManager l'enregistre (l'AtlasManager attend un autre identifiant).
            if (!(Minecraft.getInstance().getTextureManager().getTexture(s.atlasLocation()) instanceof TextureAtlas atlas)) return s;
            TextureAtlasSprite t = atlas.getSprite(v);
            return t == null || !v.equals(t.contents().name()) ? s : t;
        } catch (RuntimeException e) {
            return s; // jamais de plantage du rendu : texture d'origine
        }
    }

    static long remap(long uv, TextureAtlasSprite a, TextureAtlasSprite b) {
        float u = (UVPair.unpackU(uv) - a.getU0()) / (a.getU1() - a.getU0());
        float v = (UVPair.unpackV(uv) - a.getV0()) / (a.getV1() - a.getV0());
        return UVPair.pack(b.getU0() + u * (b.getU1() - b.getU0()), b.getV0() + v * (b.getV1() - b.getV0()));
    }

    private static final class Part implements BlockStateModelPart {
        private static final Direction[] DIRS = Direction.values();
        private final BlockStateModelPart wrapped;
        @SuppressWarnings("unchecked")
        private final List<BakedQuad>[] quads = new List[DIRS.length + 1];

        Part(BlockStateModelPart wrapped) {
            this.wrapped = wrapped;
            for (int i = 0; i <= DIRS.length; i++) quads[i] = convert(wrapped.getQuads(i < DIRS.length ? DIRS[i] : null));
        }

        private static List<BakedQuad> convert(List<BakedQuad> in) {
            List<BakedQuad> out = new ArrayList<>(in.size());
            for (BakedQuad q : in) {
                BakedQuad.MaterialInfo m = q.materialInfo();
                TextureAtlasSprite a = m.sprite(), b = violet(a);
                if (a == b) {
                    out.add(q);
                    continue;
                }
                BakedQuad.MaterialInfo n = new BakedQuad.MaterialInfo(b, m.layer(), m.itemRenderType(), m.tintIndex(), m.shade(), m.lightEmission());
                out.add(new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(),
                    remap(q.packedUV0(), a, b), remap(q.packedUV1(), a, b), remap(q.packedUV2(), a, b), remap(q.packedUV3(), a, b),
                    q.direction(), n));
            }
            return List.copyOf(out);
        }

        @Override
        public List<BakedQuad> getQuads(Direction direction) {
            return quads[direction == null ? DIRS.length : direction.ordinal()];
        }

        @Override
        public boolean useAmbientOcclusion() {
            return wrapped.useAmbientOcclusion();
        }

        @Override
        public Material.Baked particleMaterial() {
            return wrapped.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return wrapped.materialFlags();
        }
    }
}
