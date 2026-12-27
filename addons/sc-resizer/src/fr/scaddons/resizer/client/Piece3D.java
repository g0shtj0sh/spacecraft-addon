package fr.scaddons.resizer.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;

/** Faces d'une case, rangées par côté qui peut les cacher (6 = jamais). */
record Piece3D(List<BakedQuad>[] faces, Material.Baked particleMaterial, @BakedQuad.MaterialFlags int materialFlags) implements BlockStateModelPart {
    @SuppressWarnings("unchecked")
    static List<BakedQuad>[] vide() {
        List<BakedQuad>[] f = new List[7];
        for (int i = 0; i < 7; i++) f[i] = new ArrayList<>(2);
        return f;
    }

    @Override
    public List<BakedQuad> getQuads(Direction d) {
        return faces[d == null ? 6 : d.ordinal()];
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true;
    }
}
