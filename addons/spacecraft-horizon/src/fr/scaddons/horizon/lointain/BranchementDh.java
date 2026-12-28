package fr.scaddons.horizon.lointain;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiDistantGeneratorMode;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiGeneratorPlan;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiLevelLoadEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.common.wrappers.world.ServerLevelWrapper;
import com.seibel.distanthorizons.core.config.Config;
import fr.scaddons.horizon.Horizon;
import fr.scaddons.horizon.ReglagesServeur;

/** Donne à Distant Horizons notre générateur pour chaque niveau du serveur, et tient ses réglages (jamais écrits dans son fichier). */
final class BranchementDh {
    private static final String NOM = "SpaceCraft Horizon";

    private BranchementDh() {
    }

    static void brancher() {
        DhApi.events.bind(DhApiLevelLoadEvent.class, new NiveauCharge());
    }

    static void appliquer(boolean actif) {
        // Coupé, un serveur en PRE_EXISTING_ONLY enregistrerait chaque chunk jamais visité comme vide et terminé, chez lui et
        // chez les joueurs : il ne serait plus jamais fabriqué. On refuse donc les demandes. Les autres modes reprennent la main.
        boolean refuser = !actif && Config.Common.WorldGenerator.chunkGeneratorMode.get() == EDhApiDistantGeneratorMode.PRE_EXISTING_ONLY;
        Config.Common.WorldGenerator.generatorPlan.setApiValue(refuser ? EDhApiGeneratorPlan.DISABLED : null, NOM);
        int rayon = Math.min(ReglagesServeur.get().lointainRayon, Config.Server.maxGenerationRequestDistance.getTrueValue());
        Config.Server.maxGenerationRequestDistance.setApiValue(actif ? rayon : null, NOM);
    }

    static void rendreReglages() {
        Config.Common.WorldGenerator.generatorPlan.setApiValue(null, NOM);
        Config.Server.maxGenerationRequestDistance.setApiValue(null, NOM);
    }

    private static final class NiveauCharge extends DhApiLevelLoadEvent {
        @Override
        public void onLevelLoad(DhApiEventParam<EventParam> param) {
            // Distant Horizons crée sa file une demi-seconde après cet événement : notre générateur est alors en place.
            if (!(param.value.levelWrapper instanceof ServerLevelWrapper niveau)) return;
            var resultat = DhApi.worldGenOverrides.registerWorldGeneratorOverride(niveau, new GenerateurLointain(niveau));
            if (!resultat.success) Horizon.LOG.error("Terrain lointain non branché pour {} : {}", niveau.getDhIdentifier(), resultat.message);
        }
    }
}
