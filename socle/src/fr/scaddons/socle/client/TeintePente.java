package fr.scaddons.socle.client;

import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Sur un vaisseau, SpaceCraft dessine les faces inclinées en blanc (il refait leur ombre au rendu) : la teinte du bloc
 * est perdue. On garde ici le bloc en cours de maillage pour rendre à ces faces la teinte de leur bloc.
 */
public final class TeintePente {
    private static final ThreadLocal<TeintePente> EN_COURS = ThreadLocal.withInitial(TeintePente::new);

    private BlockColors couleurs;
    private BlockAndTintGetter vue;
    private BlockPos pos;
    private BlockState etat;
    private int index;
    private int teinte;

    private TeintePente() {}

    public static void debut(BlockColors couleurs, BlockAndTintGetter vue, BlockPos pos, BlockState etat) {
        TeintePente t = EN_COURS.get();
        t.couleurs = couleurs;
        t.vue = vue;
        t.pos = pos;
        t.etat = etat;
        t.index = -1;
    }

    public static void fin() {
        TeintePente t = EN_COURS.get();
        t.vue = null;
        t.etat = null;
    }

    /** Teinte de cette face, ou -1 (blanc) si elle n'est pas teintée. */
    public static int de(BakedQuad quad) {
        int i = quad.materialInfo().tintIndex();
        TeintePente t = EN_COURS.get();
        if (i < 0 || t.etat == null) return -1;
        if (i != t.index) {
            BlockTintSource s = t.couleurs.getTintSource(t.etat, i);
            t.teinte = s == null ? -1 : 0xFF000000 | s.colorInWorld(t.etat, t.vue, t.pos);
            t.index = i;
        }
        return t.teinte;
    }
}
