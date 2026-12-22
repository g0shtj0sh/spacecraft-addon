package fr.scaddons.peinture;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Finitions de la peinture. L'ORDRE EST SAUVEGARDÉ (numéro dans les marques des blocs) : ajouter à la fin, ne jamais
 * déplacer ni retirer. 30 au plus (place dans la marque). Textures : tools/materiaux.py.
 */
public enum Materiau {
    STANDARD("standard", false, false, 0),
    MAT("mat", false, false, 0),
    SATINE("satine", false, false, 0),
    BRILLANT("brillant", true, true, 0),
    BROSSE("brosse", false, true, 0),
    CHROME("chrome", true, true, 0),
    POLI("poli", false, true, 0),
    CARBONE("carbone", false, false, 0),
    CAOUTCHOUC("caoutchouc", false, false, 0),
    CERAMIQUE("ceramique", true, true, 0),
    ANODISE("anodise", true, true, 0),
    NACRE("nacre", true, true, 0),
    ROUILLE("rouille", true, false, 0),
    CAMOUFLAGE("camouflage", false, false, 0),
    DANGER("danger", false, false, 0),
    NEON("neon", true, false, 15);

    public static final int MAX = 30;
    private static final Materiau[] VALUES = values();

    public final String id;
    /** Une 2e texture non teintée se pose par-dessus (éclats blancs, rouille). */
    public final boolean dessus;
    /** Reflets peints dans la texture : l'écran le signale au joueur. */
    public final boolean reflet;
    /** Lumière propre du bloc au rendu (il n'éclaire pas les blocs autour). */
    public final int lueur;

    Materiau(String id, boolean dessus, boolean reflet, int lueur) {
        this.id = id;
        this.dessus = dessus;
        this.reflet = reflet;
        this.lueur = lueur;
    }

    public MutableComponent nom() {
        return Component.translatable("material.sc_painter." + id);
    }

    /** Numéro inconnu (addon plus récent en face) : null. */
    public static Materiau parNumero(int n) {
        return n >= 0 && n < VALUES.length ? VALUES[n] : null;
    }

    public static Materiau parId(String id) {
        for (Materiau m : VALUES) if (m.id.equals(id)) return m;
        return null;
    }
}
