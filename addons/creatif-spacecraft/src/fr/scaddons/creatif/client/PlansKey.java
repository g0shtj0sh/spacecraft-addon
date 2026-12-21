package fr.scaddons.creatif.client;

import com.spacecraft.registry.ModItems;
import fr.scaddons.creatif.Creatif;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * Plus de touche depuis la 0.2.1 : Ctrl est réservé au menu radial de SpaceCraft Painter.
 * La bibliothèque s'ouvre au CLIC DROIT dans le vide avec le plan violet (vierge ou écrit), décidé côté serveur.
 * Il ne reste ici que le test « Blueprint créatif en main », utilisé par PlansScreen.
 */
final class PlansKey {
    private PlansKey() {}

    static boolean planEnMain(Minecraft mc) {
        ItemStack s = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
        return s.is(ModItems.BLUEPRINT) && Creatif.is(s);
    }
}
