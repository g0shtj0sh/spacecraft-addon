package fr.scaddons.upscaler.mouvement;

/** Cases pleines d'un vaisseau, un bit par case : le vide autour et dedans garde ainsi le mouvement du décor. */
public final class CartePleine {
    public final int minX, minY, minZ, nx, ny, nz;
    public final int[] bits;
    /** Premier mot dans la mémoire de la carte graphique, -1 si elle n'y est pas. */
    public int place = -1;

    public CartePleine(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        nx = maxX - minX + 1;
        ny = maxY - minY + 1;
        nz = maxZ - minZ + 1;
        bits = new int[mots(nx, ny, nz)];
    }

    /** Taille en mots de 32 bits, -1 si trop grande. */
    public static int mots(long nx, long ny, long nz) {
        long cases = Math.multiplyExact(Math.multiplyExact(nx, ny), nz);
        return cases <= 0 || cases > (1L << 31) ? -1 : (int) ((cases + 31) >> 5);
    }

    public void remplir(int x, int y, int z) {
        int i = indice(x, y, z);
        if (i >= 0) bits[i >> 5] |= 1 << (i & 31);
    }

    public boolean pleine(int x, int y, int z) {
        int i = indice(x, y, z);
        return i >= 0 && (bits[i >> 5] >>> (i & 31) & 1) != 0;
    }

    private int indice(int x, int y, int z) {
        x -= minX;
        y -= minY;
        z -= minZ;
        return x < 0 || y < 0 || z < 0 || x >= nx || y >= ny || z >= nz ? -1 : (z * ny + y) * nx + x;
    }
}
