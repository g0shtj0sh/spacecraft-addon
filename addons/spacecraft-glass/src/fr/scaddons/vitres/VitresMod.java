package fr.scaddons.vitres;

import com.spacecraft.registry.ModBlocks;
import com.spacecraft.registry.ModCreativeTabs;
import fr.scaddons.socle.verre.FormesVerre;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.world.item.Item;

/** SpaceCraft Glass : la vitre de SpaceCraft dans les 12 formes de l'armure. Blocs et reprise des anciennes vitres : FormesVerre (Core). */
public final class VitresMod implements ModInitializer {
    @Override
    public void onInitialize() {
        List<Item> formes = FormesVerre.enregistrer(FormesVerre.ADDON);
        // juste après la vitre pleine, dans l'ordre des formes d'armure de SpaceCraft
        CreativeModeTabEvents.modifyOutputEvent(ModCreativeTabs.MAIN_KEY).register(o -> o.insertAfter(ModBlocks.WINDOW_BLOCK, formes.toArray(new Item[0])));
    }
}
