package fr.scaddons.etats.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Une section de plus de 256 états voyage avec les numéros globaux des blocs, dans la largeur de celui qui écrit. Le jeu la relit
 * dans la sienne : si l'un a plus d'états que l'autre (un addon de plus), tout est décalé et le joueur est éjecté.
 * Ici : lire dans la largeur annoncée par le paquet, ranger dans la nôtre. Largeurs égales, ou section à palette : chemin du jeu.
 * Un numéro inconnu reste une erreur, jamais un bloc de remplacement : refusé ici s'il ne tient pas dans notre largeur, sinon plus tard par la palette globale, comme dans le jeu.
 */
@Mixin(PalettedContainer.class)
abstract class LectureMixin<T> {
    /** Blocs d'une section ; au-delà de 8 bits il n'y a plus de palette (les biomes, 64 cases, ne sont pas concernés). */
    private static final int CASES = 4096, PALETTE = 8;

    @Shadow @Final private Strategy<T> strategy;

    @WrapOperation(method = "read", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/FriendlyByteBuf;readFixedSizeLongArray([J)[J"))
    private long[] scetats$lire(FriendlyByteBuf tampon, long[] chezNous, Operation<long[]> jeu, @Local(ordinal = 0) int bits) {
        int nous = ((StrategieAcces) strategy).scetats$largeur();
        if (bits <= PALETTE || bits == nous || strategy.entryCount() != CASES) return jeu.call(tampon, chezNous);
        if (bits > 32) throw new IllegalArgumentException("Section reçue en " + bits + " bits");
        int parLong = 64 / bits;
        long[] recu = new long[(CASES + parLong - 1) / parLong];
        jeu.call(tampon, recu);
        SimpleBitStorage de = new SimpleBitStorage(bits, CASES, recu), vers = new SimpleBitStorage(nous, CASES, chezNous);
        for (int i = 0; i < CASES; i++) vers.set(i, de.get(i));
        return chezNous;
    }
}
