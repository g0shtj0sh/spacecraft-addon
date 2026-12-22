package fr.spacecraftaddon.glass;

import com.mojang.blaze3d.vertex.QuadInstance;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.registry.ModBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3fc;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Choisit la texture connectee d'une vitre d'apres ses voisins, pour le rendu des vaisseaux. */
public final class GlassConnect {
    private static final Identifier WINDOW = Identifier.fromNamespaceAndPath("spacecraft", "block/window_block");
    private static final Map<String, TextureAtlasSprite> CACHE = new ConcurrentHashMap<>();
    private static volatile Object cacheOwner;

    private GlassConnect() {}

    public static boolean isGlass(BlockState state) {
        return state.is(ModBlocks.WINDOW_BLOCK) && BuildStage.isComplete(state);
    }

    public static BakedQuad remap(BakedQuad quad, BlockGetter getter, BlockPos pos) {
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        if (!WINDOW.equals(sprite.contents().name())) return quad;
        if (!isGlass(getter.getBlockState(pos))) return quad;

        Direction right = axis(quad, true);
        Direction down = axis(quad, false);
        if (right == null || down == null) return quad;
        Direction left = right.getOpposite();
        Direction up = down.getOpposite();

        boolean l = isGlass(getter.getBlockState(pos.relative(left)));
        boolean r = isGlass(getter.getBlockState(pos.relative(right)));
        boolean t = isGlass(getter.getBlockState(pos.relative(up)));
        boolean b = isGlass(getter.getBlockState(pos.relative(down)));
        boolean tl = l && t && isGlass(getter.getBlockState(pos.relative(left).relative(up)));
        boolean tr = r && t && isGlass(getter.getBlockState(pos.relative(right).relative(up)));
        boolean bl = l && b && isGlass(getter.getBlockState(pos.relative(left).relative(down)));
        boolean br = r && b && isGlass(getter.getBlockState(pos.relative(right).relative(down)));

        String key = bits(l, r, t, b, tl, tr, bl, br);
        TextureAtlasSprite target = lookup(key);
        if (target == null) return quad;

        float u0 = sprite.getU(0.0F), u1 = sprite.getU(1.0F);
        float v0 = sprite.getV(0.0F), v1 = sprite.getV(1.0F);
        long[] uvs = new long[4];
        for (int i = 0; i < 4; i++) {
            long packed = quad.packedUV(i);
            float fu = (UVPair.unpackU(packed) - u0) / (u1 - u0);
            float fv = (UVPair.unpackV(packed) - v0) / (v1 - v0);
            uvs[i] = UVPair.pack(target.getU(fu), target.getV(fv));
        }
        return new BakedQuad(quad.position(0), quad.position(1), quad.position(2), quad.position(3),
                uvs[0], uvs[1], uvs[2], uvs[3], quad.direction(), quad.materialInfo());
    }

    /** Direction 3D vers laquelle U (ou V) augmente sur ce quad. */
    private static Direction axis(BakedQuad quad, boolean alongU) {
        float[] u = new float[4];
        float[] v = new float[4];
        for (int i = 0; i < 4; i++) {
            long packed = quad.packedUV(i);
            u[i] = UVPair.unpackU(packed);
            v[i] = UVPair.unpackV(packed);
        }
        float[] main = alongU ? u : v;
        float[] other = alongU ? v : u;
        for (int a = 0; a < 4; a++) {
            for (int c = 0; c < 4; c++) {
                if (a == c) continue;
                if (Math.abs(other[a] - other[c]) > 1.0E-6F) continue;
                if (main[c] - main[a] <= 1.0E-6F) continue;
                Vector3fc pa = quad.position(a);
                Vector3fc pc = quad.position(c);
                float dx = pc.x() - pa.x();
                float dy = pc.y() - pa.y();
                float dz = pc.z() - pa.z();
                float ax = Math.abs(dx), ay = Math.abs(dy), az = Math.abs(dz);
                if (ax >= ay && ax >= az) return dx > 0 ? Direction.EAST : Direction.WEST;
                if (ay >= ax && ay >= az) return dy > 0 ? Direction.UP : Direction.DOWN;
                return dz > 0 ? Direction.SOUTH : Direction.NORTH;
            }
        }
        return null;
    }

    private static String bits(boolean... flags) {
        StringBuilder sb = new StringBuilder("g_");
        for (boolean f : flags) sb.append(f ? '1' : '0');
        return sb.toString();
    }

    private static TextureAtlasSprite lookup(String key) {
        TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        if (cacheOwner != atlas) {
            CACHE.clear();
            cacheOwner = atlas;
        }
        return CACHE.computeIfAbsent(key,
                k -> atlas.getSprite(Identifier.fromNamespaceAndPath("spacecraft_glass", "block/ctm/" + k)));
    }
}
