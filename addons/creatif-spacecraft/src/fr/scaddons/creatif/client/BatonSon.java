package fr.scaddons.creatif.client;

import fr.scaddons.creatif.Creatif;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** Bourdonnement du rayon, chez chaque joueur proche : il suit le porteur, monte pendant la charge et s'arrête avec le transport. */
final class BatonSon extends AbstractTickableSoundInstance {
    private final Player joueur;
    private final BatonClient.Porteur porteur;

    BatonSon(Player joueur, BatonClient.Porteur porteur) {
        super(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Creatif.MOD_ID, "baton.tenue")), SoundSource.PLAYERS,
            SoundInstance.createUnseededRandom());
        this.joueur = joueur;
        this.porteur = porteur;
        looping = true;
        volume = 0.4F;
        placer();
    }

    private void placer() {
        x = joueur.getX();
        y = joueur.getEyeY();
        z = joueur.getZ();
    }

    @Override
    public void tick() {
        if (joueur.isRemoved() || BatonClient.PORTES.get(joueur.getId()) != porteur) {
            stop();
            return;
        }
        placer();
        float c = BatonClient.charge(porteur);
        pitch = 1.0F + 0.7F * c;
        volume = 0.4F + 0.4F * c;
    }
}
