package fr.scaddons.peinture.client;

import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/** Partie de modèle dont les faces non teintées (index -1) passent à l'index 0. Calculé une fois. */
final class TintedPart implements BlockStateModelPart {
    private static final Direction[] DIRS = Direction.values();

    private final BlockStateModelPart wrapped;
    @SuppressWarnings("unchecked")
    private final List<BakedQuad>[] quads = new List[DIRS.length + 1];

    TintedPart(BlockStateModelPart wrapped) {
        this.wrapped = wrapped;
        for (int i = 0; i <= DIRS.length; i++) {
            Direction d = i < DIRS.length ? DIRS[i] : null;
            quads[i] = retint(wrapped.getQuads(d));
        }
    }

    private static List<BakedQuad> retint(List<BakedQuad> in) {
        List<BakedQuad> out = new ArrayList<>(in.size());
        for (BakedQuad q : in) {
            BakedQuad.MaterialInfo m = q.materialInfo();
            if (m.tintIndex() != -1) {
                out.add(q); // déjà teinté (ou repère interne de SpaceCraft, ex. 9 = rotor) : on n'y touche pas
            } else {
                BakedQuad.MaterialInfo t = new BakedQuad.MaterialInfo(m.sprite(), m.layer(), m.itemRenderType(), 0, m.shade(), m.lightEmission());
                out.add(new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(),
                    q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(), q.direction(), t));
            }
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
