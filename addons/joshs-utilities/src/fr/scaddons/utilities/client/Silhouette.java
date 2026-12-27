package fr.scaddons.utilities.client;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.utilities.Proue;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.*;
import net.minecraft.world.level.EmptyBlockGetter;

/** Le vrai vaisseau vu de dessus, proue en haut, dans une boîte de l'écran : ses couleurs, son contour, et la distance autour. */
final class Silhouette {
    static final int L = 114, H = 140; private static final int BORD = 13;
    final int[] teintes = new int[L * H]; final float[] loin = new float[L * H]; private final int[][] traits; final int bas, haut, gauche, droite;
    /** Une case du vaisseau, à sa place dans la boîte. */
    final java.util.function.Function<BlockPos, int[]> ou;
    @FunctionalInterface interface Peintre { int a(int x, int y, int teinte, float loin); }

    static Silhouette de(ShipEntity v) { return v == null || v.getStorage().bounds() == null ? null : new Silhouette(v.getStorage()); }
    private Silhouette(ShipBlockStorage s) {
        Proue p = Proue.de(s); var b = s.bounds(); Direction d = p.avant().getClockWise(), a = p.avant(); int l = d.getAxis().choose(b.getXSpan(), b.getYSpan(), b.getZSpan()), h = a.getAxis().choose(b.getXSpan(), b.getYSpan(), b.getZSpan());
        int[] vus = new int[l * h], y0 = new int[l * h]; Arrays.fill(y0, Integer.MIN_VALUE);
        s.forEachBlock((x, y, z, e) -> { int i = place(d, x, z, b.minX(), b.maxX(), b.minZ(), b.maxZ()), j = h - 1 - place(a, x, z, b.minX(), b.maxX(), b.minZ(), b.maxZ()), k = j * l + i; if (y > y0[k]) { y0[k] = y; int c = e.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col; vus[k] = 0xFF000000 | (c == 0 ? 0x9AA0A4 : c); } });
        float t = Math.min((L - 2 * BORD) / (float) l, (H - 2 * BORD) / (float) h); t = Math.min(t, 6); float ox = (L - l * t) / 2, oy = (H - h * t) / 2; bas = Math.round(oy + h * t); haut = Math.round(oy); gauche = Math.round(ox); droite = Math.round(ox + l * t);
        for (int y = 0; y < H; y++) for (int x = 0; x < L; x++) { int i = (int) Math.floor((x + .5F - ox) / t), j = (int) Math.floor((y + .5F - oy) / t); if (i < 0 || j < 0 || i >= l || j >= h) continue;
            int c = vus[j * l + i]; if (c == 0 && t < 1) for (int v = Math.max(0, j - 1); v <= Math.min(h - 1, j + 1) && c == 0; v++) c = vus[v * l + i]; teintes[y * L + x] = c; }
        int r = 12; for (int y = 0; y < H; y++) for (int x = 0; x < L; x++) { float m = 99; if (teintes[y * L + x] != 0) m = 0; else for (int v = Math.max(0, y - r); v <= Math.min(H - 1, y + r); v++) for (int u = Math.max(0, x - r); u <= Math.min(L - 1, x + r); u++) if (teintes[v * L + u] != 0) m = Math.min(m, (float) Math.hypot(u - x, v - y)); loin[y * L + x] = m; }
        traits = new int[H][L]; float u = t; ou = q -> new int[] {Math.round(ox + (place(d, q.getX(), q.getZ(), b.minX(), b.maxX(), b.minZ(), b.maxZ()) + .5F) * u), Math.round(oy + (h - .5F - place(a, q.getX(), q.getZ(), b.minX(), b.maxX(), b.minZ(), b.maxZ())) * u)};
    }
    private static int place(Direction d, int x, int z, int x0, int x1, int z0, int z1) { return switch (d) { case EAST -> x - x0; case WEST -> x1 - x; case SOUTH -> z - z0; default -> z1 - z; }; }
    boolean bord(int x, int y) { return teintes[y * L + x] != 0 && loinDuVide(x, y); }
    private boolean loinDuVide(int x, int y) { return x == 0 || y == 0 || x == L - 1 || y == H - 1 || teintes[y * L + x - 1] == 0 || teintes[y * L + x + 1] == 0 || teintes[(y - 1) * L + x] == 0 || teintes[(y + 1) * L + x] == 0; }
    /** Les couleurs, calculées seulement quand il le faut. */
    void peindre(Peintre p) { for (int y = 0; y < H; y++) for (int x = 0; x < L; x++) traits[y][x] = p.a(x, y, teintes[y * L + x], loin[y * L + x]); }
    /** Une suite de points de même couleur = un seul rectangle. */
    void dessiner(GuiGraphicsExtractor g, int x0, int y0) { for (int y = 0; y < H; y++) for (int x = 0; x < L; ) { int c = traits[y][x], d = x; while (++x < L && traits[y][x] == c) { } if (c != 0) g.fill(x0 + d, y0 + y, x0 + x, y0 + y + 1, c); } }
}
