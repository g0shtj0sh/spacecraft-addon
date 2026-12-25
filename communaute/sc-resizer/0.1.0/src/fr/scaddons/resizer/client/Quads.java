package fr.scaddons.resizer.client;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

final class Quads {
    private Quads() {}

    /** p : 4 points ; uv : 4 couples en part d'image (0 à 1). */
    static BakedQuad quad(double[][] p, double[][] uv, Direction sens, BakedQuad.MaterialInfo m) {
        TextureAtlasSprite s = m.sprite();
        Vector3f[] v = new Vector3f[4];
        long[] t = new long[4];
        for (int i = 0; i < 4; i++) {
            v[i] = new Vector3f((float) p[i][0], (float) p[i][1], (float) p[i][2]);
            t[i] = UVPair.pack(s.getU((float) uv[i][0]), s.getV((float) uv[i][1]));
        }
        return new BakedQuad(v[0], v[1], v[2], v[3], t[0], t[1], t[2], t[3], sens, m);
    }
}
