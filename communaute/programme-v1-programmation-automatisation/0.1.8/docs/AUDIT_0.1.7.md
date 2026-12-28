# Audit de non-redondance — 0.1.7
## Sources consultées
Le 28 décembre 2026, parcours des 51 articles du wiki officiel, dont les dix chapitres du bloc programmable, puis de la documentation communautaire et du catalogue d'addons. Comparaison avec les signatures publiques du JAR SpaceCraft 0.3.0 fourni par le joueur. Les sites peuvent évoluer indépendamment de ce JAR.

- https://spacecraftmc.fr/wiki/bloc-programmable/proprietes — propriétés natives
- https://spacecraftmc.fr/wiki/bloc-programmable/fonctions — fonctions natives
- https://spacecraftmc.fr/wiki/bloc-programmable/grille — agrégats natifs
- https://spacecraftmc.fr/wiki/bloc-programmable/trouver-des-blocs — portée des références
- https://spacecraftmc.fr/wiki/bloc-programmable/limites-erreurs — limites et droits
- https://spacecraftmc.fr/wiki/construction/paliers-integrite — intégrité et construction progressive
- https://spacecraftmc.fr/wiki/le-serveur/economie — économie existante
- https://addons-spacecraftmc.fr/autres — calculateur de vaisseau et thème Prism ; aucun équivalent du Market ou du scanner présenté.
- https://addons-spacecraftmc.fr/bibliotheque?type=addon — catalogue communautaire consulté ; Robot Printer et SpaceBuild Ship couvrent la fabrication à partir de plans, SpaceStorage couvre le stockage central. Le contrôleur de reconstruction reste supprimé. Aucun équivalent explicite du scanner local d'intégrité ou de la vente de licences GS n'a été identifié dans les descriptions du catalogue visible.

## Propriétés ajoutées par l'addon
| Propriété | Analyse | Décision |
|---|---|---|
| p1_integrity_pct | La propriété GS native integrity donne déjà l'intégrité relative. | Retirée ; utiliser get(bloc,"integrity") * 100. |
| p1_revision | Suivi de la version de source, distinct de running/error. | Garder |
| p1_instructions_last_run | Compteur de pas du dernier lancement. | Garder |
| p1_launch_mode | Période configurée (ou manuel), distinct de running. | Garder |
| p1_runs | Nombre d'exécutions rapportées par l'entité. | Garder |
| p1_actions_last_run | Nombre d'actions de la dernière exécution. | Garder |
| p1_cost_last_run | Coût natif du lancement, distinct des étapes et actions. | Garder |
| p1_delay_s | Délai configuré, distinct du temps restant. | Garder |
| p1_charge_mode | Mode de batterie, distinct du niveau et des flux. | Garder |
| p1_solar_output_mw | Production d'un panneau, non exposée par le GS documenté. | Garder |
| p1_reactor_fuel_mwh | Énergie du combustible entamé, distincte du débit de production. | Garder |
| p1_power_demand_mw | Demande totale du rapport, distincte de power_satisfaction. | Garder |
| p1_power_generated_mw | Production renouvelable et combustible utilisée, hors batteries. | Garder |
| p1_grid_block_count | Taille de grille, distincte de sa masse. | Garder |
| p1_epoch_s | Horloge civile du serveur ; tick() est un compteur de jeu. | Garder |
| p1_paris_hour | Composante heure civile Europe/Paris. | Garder |
| p1_paris_minute | Composante minute. | Garder |
| p1_paris_second | Composante seconde. | Garder |

17 propriétés conservées. Les composantes d'heure se recouvrent conceptuellement avec le timestamp, mais elles ne sont pas des doublons d'une fonction native et évitent de refaire les conversions de fuseau horaire dans GS. La documentation emploie la référence native me(), non self().

## Scanner
Les recherches GS concernent les blocs logiques et ne fournissent pas un relevé des éléments passifs de structure. Le scanner est un bloc autonome de lecture : aucun plan/projection, aucun contrôle de réparation. La portée géométrique est indépendante de canInteract (qui teste la portée joueur) ; les autorisations sont vérifiées par GridRights, ContainerOwnership et mayInteract, sans chargement de chunks. Les données de construction viennent de ChunkConstructionStore et ConstructionAccess ; les fissures vanilla de VanillaBlockDamage. Seuls les vaisseaux fixes sont couverts (pas le repère des entités-vaisseaux mobiles). Pour les blocs inachevés, la cause n'est pas déductible à partir d'une photographie d'intégrité.

## Market
Ne remplace pas le commerce d'objets existant. Les quatre onglets portent sur les scripts, leurs licences et leurs versions uniquement. Le client ne reçoit pas le code privé acheté par le formulaire ; paramètres dans la zone de code du terminal natif. La signature publique ScriptCompiler.compile est utilisée pour valider une publication avant de la proposer. Démo solo exclusivement, avec crédits fictifs, sans persistance des licences ni sécurité contre l'administrateur.

## Limites de vérification
Le code natif inspecté est précisément la version 0.3.0 fournie. Compilation Java 21 hors réseau avec ABI de déclaration et tests sur fixtures ; pas de lancement d'un véritable Minecraft 26.2/Java 25 ici. Les tests de compatibilité et le plan de test en jeu restent nécessaires. Le catalogue communautaire peut changer et les descriptions ne garantissent pas l'absence d'une fonction cachée dans chaque addon tiers.
