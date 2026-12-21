package fr.scaddons.socle;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Arrays;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;

/**
 * Les marques d'un ensemble de blocs (un chunk du monde, ou un vaisseau) : position (BlockPos.asLong) -> entier.
 * Chaque addon lit / écrit son « canal » dans l'entier (voir Canal). 0 = aucune marque : jamais stocké.
 * RÈGLE : un objet Marques déjà publié (attaché à un chunk, à un vaisseau, envoyé au client) n'est plus modifié ;
 * on en fait une copie (copie()), on la change, puis on la remet. Le rendu (autres fils) lit donc sans risque.
 */
public final class Marques {
    public static final Marques VIDE = new Marques();

    private final Long2IntOpenHashMap map;

    public Marques() {
        this.map = new Long2IntOpenHashMap();
    }

    private Marques(Long2IntOpenHashMap map) {
        this.map = map;
    }

    public int get(long pos) {
        return map.get(pos);
    }

    public boolean isEmpty() {
        return map.isEmpty();
    }

    public int size() {
        return map.size();
    }

    public Marques copie() {
        return new Marques(new Long2IntOpenHashMap(map));
    }

    /** Sur une COPIE seulement. Vrai si la valeur a changé. */
    public boolean set(long pos, int value) {
        if (value == 0) {
            return map.remove(pos) != 0;
        }
        return map.put(pos, value) != value;
    }

    public void forEach(PosValeur f) {
        for (Long2IntMap.Entry e : map.long2IntEntrySet()) f.accept(e.getLongKey(), e.getIntValue());
    }

    public long[] positions() {
        return map.keySet().toLongArray();
    }

    public interface PosValeur {
        void accept(long pos, int valeur);
    }

    /** Fusion : les valeurs de b remplacent celles de a (renvoie une nouvelle instance). */
    public static Marques fusion(Marques a, Marques b) {
        if (a == null || a.isEmpty()) return b == null ? VIDE : b;
        if (b == null || b.isEmpty()) return a;
        Marques r = a.copie();
        b.forEach(r::set);
        return r;
    }

    private static Marques of(long[] p, int[] v) {
        Long2IntOpenHashMap m = new Long2IntOpenHashMap(p.length);
        for (int i = 0; i < Math.min(p.length, v.length); i++) if (v[i] != 0) m.put(p[i], v[i]);
        return new Marques(m);
    }

    private long[] keysSorted() {
        long[] k = map.keySet().toLongArray();
        Arrays.sort(k);
        return k;
    }

    private int[] valuesFor(long[] keys) {
        int[] v = new int[keys.length];
        for (int i = 0; i < keys.length; i++) v[i] = map.get(keys[i]);
        return v;
    }

    private record Brut(long[] p, int[] v) {}

    /** NBT : { p: long[], v: int[] }. */
    public static final Codec<Marques> CODEC = RecordCodecBuilder.<Brut>create(i -> i.group(
            Codec.LONG_STREAM.fieldOf("p").forGetter(b -> LongStream.of(b.p())),
            Codec.INT_STREAM.fieldOf("v").forGetter(b -> IntStream.of(b.v())))
        .apply(i, (p, v) -> new Brut(p.toArray(), v.toArray())))
        .xmap(b -> of(b.p(), b.v()), m -> {
            long[] k = m.keysSorted();
            return new Brut(k, m.valuesFor(k));
        });

    /** Réseau : nombre, puis (position, valeur). */
    public static final StreamCodec<ByteBuf, Marques> STREAM_CODEC = StreamCodec.of((buf, m) -> {
        long[] k = m.map.keySet().toLongArray();
        VarInt.write(buf, k.length);
        for (long p : k) {
            buf.writeLong(p);
            VarInt.write(buf, m.map.get(p));
        }
    }, buf -> {
        int n = VarInt.read(buf);
        if (n < 0 || n > 4_000_000) throw new IllegalArgumentException("marques : taille " + n);
        Long2IntOpenHashMap m = new Long2IntOpenHashMap(n);
        for (int i = 0; i < n; i++) {
            long p = buf.readLong();
            int v = VarInt.read(buf);
            if (v != 0) m.put(p, v);
        }
        return new Marques(m);
    });
}
