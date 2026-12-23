package fr.scaddons.medical.client;

import com.spacecraft.client.render.ship.ShipPartRenderers;
import fr.scaddons.medical.MedicalMod;
import fr.scaddons.medical.OuvrirVestiairePayload;
import fr.spacecraftsuit.client.gui.SuitTabs;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.gui.screens.MenuScreens;

public final class MedicalClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MenuScreens.register(MedicalMod.MENU, SalleScreen::new);
        Arceau.enregistrer();
        BlockEntityRendererRegistry.register(MedicalMod.MEDICAL_ENTITE, contexte -> new ArceauRenderer());
        ShipPartRenderers.register(new ArceauVaisseau());
        ClientPlayNetworking.registerGlobalReceiver(OuvrirVestiairePayload.TYPE, (paquet, contexte) -> SuitTabs.openSuitScreen());
    }

    /** Vrai en jeu, si le serveur a l'addon. Ailleurs, SpaceCraft Suit garde son onglet. */
    public static boolean vestiaireObligatoire() {
        return ClientPlayNetworking.canSend(MedicalMod.CANAL);
    }
}
