package fr.scaddons.creatif.client;

import com.spacecraft.blueprint.BlueprintFileNames;
import com.spacecraft.blueprint.BlueprintIndex;
import com.spacecraft.blueprint.BlueprintItem;
import com.spacecraft.blueprint.BlueprintLibrary;
import com.spacecraft.blueprint.BlueprintRef;
import com.spacecraft.client.projection.ClientBlueprintLibrary;
import fr.scaddons.creatif.plans.PlansPayloads;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Ce que l'écran des plans sait et fait, sans rien dessiner : dossier du PC, recherche, plan en main, envois, dernière erreur. */
final class DossierPlans {
    /** Où en est le Blueprint créatif : absent de la main, vierge, ou avec un plan dedans. */
    enum Main { ABSENT, VIERGE, ECRIT }

    private final Minecraft mc;
    private final Runnable change;
    private String cherche = "";
    private int lectures;
    private boolean envoi;
    private @Nullable Component erreur;

    /** {@code change} : appelé sur le fil du jeu quand la liste est à refaire. */
    DossierPlans(Minecraft mc, Runnable change) {
        this.mc = mc;
        this.change = change;
    }

    BlueprintLibrary fichiers() {
        return ClientBlueprintLibrary.library(mc);
    }

    static Component mot(String cle, Object... valeurs) {
        return Component.translatable("gui.sc_creatif.plans." + cle, valeurs);
    }

    // Liste

    void chercher(String texte) {
        cherche = BlueprintFileNames.key(texte.strip());
        change.run();
    }

    List<BlueprintIndex.Entry> trouves() {
        return fichiers().entries().stream().filter(this::correspond).toList();
    }

    private boolean correspond(BlueprintIndex.Entry plan) {
        return cherche.isEmpty() || List.of(plan.info().name(), plan.stem()).stream().map(BlueprintFileNames::key).anyMatch(nom -> nom.contains(cherche));
    }

    /** Pourquoi la liste est vide. */
    Component vide() {
        return mot(lectures > 0 ? "reading" : cherche.isEmpty() ? "empty" : "no_match");
    }

    void relire() {
        erreur = null;
        lectures++;
        fichiers().refreshAsync().whenCompleteAsync((bilan, panne) -> {
            lectures--;
            change.run();
        }, mc);
    }

    // Plan en main

    Main main() {
        if (!PlansKey.planEnMain(mc)) return Main.ABSENT;
        return enMain() == null ? Main.VIERGE : Main.ECRIT;
    }

    @Nullable BlueprintRef enMain() {
        return PlansKey.planEnMain(mc) ? BlueprintItem.ref(mc.player.getMainHandItem()) : null;
    }

    boolean occupe() {
        return envoi || ClientBlueprintLibrary.uploading();
    }

    /** Faux avec un serveur resté en 0.7.0 ou avant. */
    static boolean serveurDecharge() {
        return ClientPlayNetworking.canSend(PlansPayloads.Decharger.TYPE);
    }

    // Gestes

    void charger(BlueprintIndex.Entry plan, Runnable reussi) {
        erreur = null;
        envoi = true;
        ClientBlueprintLibrary.upload(mc, ClientBlueprintLibrary.mainHand(), plan.id()).thenAccept(parti -> {
            envoi = false;
            if (parti) reussi.run();
        });
    }

    /** Le serveur vide l'objet, l'écran suit quand il revient vierge. Le fichier du PC ne bouge pas. */
    void decharger() {
        BlueprintRef plan = enMain();
        if (plan == null) return;
        erreur = null;
        ClientPlayNetworking.send(new PlansPayloads.Decharger(plan.id()));
    }

    void renommer(BlueprintIndex.Entry plan, String nom) {
        String panne = RenommerPlan.renommer(fichiers(), plan, nom);
        relire();
        if (panne != null) erreur = mot("error", panne);
    }

    void supprimer(BlueprintIndex.Entry plan) {
        erreur = fichiers().delete(plan.id()) ? null : mot("error", plan.fileName());
        change.run();
    }

    @Nullable Component erreur() {
        return erreur;
    }
}
