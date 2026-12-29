# Compatibilité avec SpaceCraft

Référence : SpaceCraft **0.4.1** (`8411857a`, protocole 8). Le jar est une dépendance externe, sous licence « tous droits réservés » : aucun code ni aucune texture n'en est recopié.

## Principe

L'addon passe par les registres publics chaque fois qu'ils existent (actions, propriétés, étiquettes, recettes). Quand il n'y a pas d'entrée publique, il utilise trois petites passerelles et des mixins courts. SpaceCraft reste seul maître des PV, du bouclier, de l'énergie, des alliances et des protections.

## Passerelles

Ces classes de l'addon (`com.spacecraftcombat.bridge`) appellent des fonctions internes de SpaceCraft, retrouvées par leur nom au démarrage. Elles ne contiennent aucune règle de jeu ni aucun code de SpaceCraft. Si une fonction a changé, le jeu s'arrête au lancement en la nommant.

| Classe | Raison |
|---|---|
| `CombatBridge` | Trajet réel des tirs contre vaisseaux et monde |
| `ShieldBridge` | Bouclier : charge, délais et rupture natifs |
| `ControlBridge` | Lecture des gyroscopes |

## Mixins

| Mixin | Raison |
|---|---|
| `ConstructionDefinitions` | Ajouter les blocs à l'outil de construction, dont la liste est fermée |
| `BlockMass`, `BlockRoles` | Masse et catégorie de ces blocs |
| `ConstructionService` | Garder un module achevé utilisable au-dessus de 10 % de PV |
| `SEBlockEntity` | Garder l'état d'avarie et d'EMP avec le bloc |
| `PowerNetwork` | Plafonner les demandes (profils, réserve, relais) avant le calcul natif |
| `Battery`, `Output`, `Machine`, `Thruster`, `ShipController`, `ShieldGenerator`, `Turret` | Appliquer la perte d'efficacité des modules abîmés |
| `Weapon` | Tir rééquilibré de la Gatling et du lance-missiles fixes ; coupé par `rebalanceNativeWeapons` |
| `TurretTargeting` | Mode strict des tourelles natives ; coupé par `strictTurrets` |
| `WeaponSettings` | Mode `auto` actif aussi en multijoueur ; coupé par `multiplayerWeapons` |

Un changement de SpaceCraft dans l'une de ces classes peut empêcher le démarrage. L'addon n'accepte donc que la série 0.4.x, et chaque nouvelle version est à revérifier avec `gradlew build`.

## Choix à connaître

- **Son propre vaisseau** : l'exclusion native est gardée, un tir ne touche pas le vaisseau qui l'a lancé.
- **Vaisseaux amarrés** : l'ordinateur de visée doit être sur le vaisseau du pilote. Ses parties articulées comptent, un vaisseau seulement amarré n'apporte rien.
- **Armes natives** : même bloc, même stock, même recette. Seul le tir passe par l'addon, donc jamais de dégâts en double.
- **Apparence du lance-missiles natif** : gardée. Le modèle `missiles_standard` fourni n'est pas utilisé.
- **Animation `surchauffe`** des modèles : non utilisée, car le cahier des charges n'a pas de surchauffe en V1.
- **Autres mods** : aucun essai fait avec d'autres addons de SpaceCraft, dont SpaceCraft Mobs.
