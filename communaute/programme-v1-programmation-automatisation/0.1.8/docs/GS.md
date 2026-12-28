# Documentation GS – programme_v1 0.1.8
Toutes ces propriétés sont prévues via get(reference, "p1_..."). Ne pas les utiliser avant le test de compatibilité en jeu. Elles sont numériques et n'ajoutent pas de nouvelles fonctions au compilateur. Le préfixe évite d'écraser une propriété native.
-1 = indisponible ou type incompatible ; ne pas interpréter comme zéro.

| Propriété | Référence | Signification |
|---|---|---|
| p1_revision | Programme | Compteur sourceVersion natif. Sémantique de persistance et sauvegarde identique à vérifier ; pas d'identité d'éditeur. |
| p1_instructions_last_run | Programme | lastSteps natif après au moins une exécution. |
| p1_launch_mode | Programme | 0 = manuel ; 1, 10, 100 = périodes en ticks. Lecture seulement. |
| p1_runs | Programme | Nombre d'exécutions rapporté par le bloc natif. |
| p1_actions_last_run | Programme | Nombre d'actions de la dernière exécution rapportée. |
| p1_cost_last_run | Programme | Coût natif du dernier lancement. |
| p1_delay_s | Minuterie | Délai configuré = delayTicks / 20 ; pas la durée restante réelle, lecture seulement. |
| p1_charge_mode | Batterie | 0 = auto, 1 = recharge, 2 = décharge. Lecture seulement. |
| p1_solar_output_mw | Panneau solaire | Valeur output native, MW selon le modèle énergétique SpaceCraft. |
| p1_reactor_fuel_mwh | Réacteur | Combustible entamé (fuelMWh), MWh ; ne représente pas un nombre de lingots. |
| p1_power_demand_mw | Bloc sur grille | Demande totale du dernier rapport du réseau électrique local. |
| p1_power_generated_mw | Bloc sur grille | Somme renewableUsed + fuelUsed, exclut décharge batterie. |
| p1_grid_block_count | Bloc sur grille | Taille native BlockGrid.size() ; portée exacte à vérifier sur grille amarrée. |
| p1_epoch_s | Tout bloc accessible | Timestamp Unix réel du serveur, secondes. |
| p1_paris_hour | Tout bloc accessible | Heure réelle à Paris (0–23). |
| p1_paris_minute | Tout bloc accessible | Minute à Paris (0–59). |
| p1_paris_second | Tout bloc accessible | Seconde à Paris (0–59). |

## Exemple A — horloge réelle
~~~lua
var moi = me()
var h = get(moi, "p1_paris_hour")
var m = get(moi, "p1_paris_minute")
var s = get(moi, "p1_paris_second")
echo("PARIS :", h, ":", m, ":", s)
echo("Timestamp :", get(moi, "p1_epoch_s"))
~~~
La zone Europe/Paris prend en compte l'heure d'été ; les trois lectures séparées peuvent chevaucher un changement de minute.

## Exemple B — révision
Nommer un bloc programmable de test TEST_A.
~~~lua
persist var avant = -1
var p = block("TEST_A")
if p != nil then
    var revision = get(p, "p1_revision")
    if revision >= 0 then
        if avant >= 0 and avant != revision then
            echo("MODIFICATION :", avant, "->", revision)
        end
        avant = revision
        echo("Revision :", revision)
    else
        echo("Revision indisponible")
    end
end
~~~
Ne pas déduire le pseudo d'un éditeur. Tester sauvegarde identique, modification réelle, redémarrage et exécution sans modification.

## Exemple C — énergie
~~~lua
var moi = me()
echo("DEMANDE MW :", get(moi, "p1_power_demand_mw"))
echo("PRODUCTION MW :", get(moi, "p1_power_generated_mw"))
echo("BLOCS :", get(moi, "p1_grid_block_count"))
~~~
Comparer au terminal natif : la production solaire + combustible exclut la décharge des batteries.

## Exemple D — intégrité locale
~~~lua
var cible = block("CARGO_TEST")
if cible != nil then
    var etat = get(cible, "integrity")
    if etat != nil then
        echo("INTEGRITE :", etat * 100, "%")
    else
        echo("Mesure indisponible")
    end
end
~~~


## Paramètres de publication Market
`param("nom")` est une convention **du prototype Market**, pas une fonction du GS natif. Elle est remplacée par une valeur typée avant compilation du programme publié. Elle ne s'utilise pas dans un bloc ordinaire sans installation via le Market. Voir README.md.

## Migration 0.1.7
La propriété `p1_integrity_pct` a été supprimée car la propriété native `integrity` fournit déjà la fraction d'intégrité (0–1) des blocs fonctionnels. L'exemple D montre comment obtenir le pourcentage. Les 17 autres propriétés restent disponibles dans l'addon, pas dans SpaceCraft de base.
