# Configuration

Deux fichiers, créés au premier lancement dans `config/spacecraft_combat/`. En multijoueur, **seuls ceux du serveur comptent**.

- `armement.json` : une **surcharge** du catalogue. On n'y écrit que ce qu'on change.
- `reglages.json` : les règles générales.

`/spacecraftcombat reload` relit les deux fichiers. En cas d'erreur, la commande nomme le fichier et la clé, et garde le dernier état valide. `/spacecraftcombat status` montre l'état actif. Ces commandes demandent le niveau opérateur 2.

## reglages.json

| Clé | Défaut | Effet |
|---|---|---|
| `rebalanceNativeWeapons` | `true` | Gatling et lance-missiles fixes suivent le catalogue. `false` : ils redeviennent ceux de SpaceCraft. |
| `strictTurrets` | `true` | Les tourelles natives ne visent plus les vaisseaux. `false` : comportement natif. |
| `multiplayerWeapons` | `true` | Les armes tirent aussi en multijoueur quand SpaceCraft est en mode `auto`. `false` : elles y restent coupées jusqu'à `/spacecraft weapons mode on`. |
| `playerDamageScale` | `0.1` | Part des dégâts d'arme appliquée aux joueurs et créatures. |
| `maxShotsPerLevel` | `4096` | Tirs simultanés par dimension. |
| `maxInterceptorsPerLevel` | `256` | Intercepteurs anti-IEM simultanés par dimension. |
| `damageCurve` | `true` | Les modules abîmés perdent en efficacité. |
| `diagnostics` | `false` | Messages techniques dans le journal. |
| `empExcludedBlocks` | `[]` | Blocs que l'EMP ne coupe jamais, par exemple `["spacecraft:cockpit"]`. |
| `profilesPercent` | voir fichier | Parts Armes, Défense, Propulsion, Spéciaux et Survie de chaque profil. |

## Exemple : surcharger une arme

Ce contenu d'`armement.json` porte le canon ionique à 30 de dégâts et laisse tout le reste au défaut :

```json
{
  "schemaVersion": 6,
  "weapons": [
    { "id": "ion_cannon", "damagePerProjectile": 30 }
  ]
}
```

Le fichier complet, avec toutes les clés, est `data/spacecraft_combat/armement-v1.json` dans le jar.

## Armes

Dégâts et cadence sont ceux du catalogue. Les effets sur le bouclier et la coque multiplient les dégâts.

| Arme | Type | Dégâts | Tirs/s | Portée (m) | Vitesse (m/s) | kW | Bouclier | Coque |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| Gatling | cinétique | 10 | 10 | 400 | 400 | 25 | ×0,75 | ×1 |
| Mitrailleuse lourde | cinétique | 20 | 6 | 450 | 450 | 40 | ×0,75 | ×1 |
| Canon automatique | cinétique | 40 | 3 | 600 | 500 | 60 | ×0,75 | ×1 |
| Canon lourd | cinétique | 100 | 1,5 | 700 | 550 | 100 | ×0,75 | ×1 |
| Canon ionique | ionique | 25 | 4 | 500 | 400 | 400 | ×2 | ×0,25 |
| Canon ionique lourd | ionique | 80 | 1,5 | 650 | 350 | 800 | ×2 | ×0,25 |
| Laser léger | énergie | 8 | 10 | 500 | instantané | 300 | ×1 | ×1 |
| Laser lourd | énergie | 40 | 2,5 | 750 | instantané | 700 | ×1 | ×1 |
| Plasma léger | plasma | 40 | 3 | 200 | 180 | 500 | ×0,75 | ×1,75 |
| Plasma moyen | plasma | 90 | 1,5 | 250 | 150 | 900 | ×0,75 | ×1,75 |
| Plasma lourd | plasma | 180 | 0,8 | 300 | 120 | 1500 | ×0,75 | ×1,75 |
| Lance-missiles léger | explosif | 100 | 0,8 | 600 | 240 | 40 | ×0,5 | ×1,5 |
| Canon d'artillerie explosive | explosif | 150 | 0,5 | 700 | 250 | 80 | ×0,5 | ×1,5 |
| Lance-missiles standard | explosif | 200 | 0,4 | 800 | 200 | 50 | ×0,5 | ×1,5 |
| Lance-missiles lourd | explosif | 400 | 0,2 | 900 | 165 | 80 | ×0,5 | ×1,5 |
| Lance-torpilles | explosif | 800 | 0,1 | 1000 | 100 | 100 | ×0,5 | ×1,5 |
| Railgun | perforant | 300 | 1/6 | 1200 | 1200 | 1200 | ×0,5 | ×1 |
| Canon à fragmentation | fragmentation | 8×18 | 1,5 | 300 | 450 | 75 | ×0,25 | ×0,75 |
| Canon EMP | EMP | 60 | 1 | 400 | 320 | 750 | ×0,25 | ×0 |
| Disrupteur | disruption | 40 | 2 | 450 | 600 | 500 | ×1,5 | ×0,1 |

- **Railgun** : 40 ticks de maintien, 4 800 kJ par tir, traverse 3 blocs au plus. Relâcher annule la charge.
- **Canon EMP** : 200 points sur les modules à 3 blocs ou moins. À 400 points en moins de 5 s, le module s'arrête 3 s, puis il est immunisé 8 s.
- **Disrupteur** : suspend la recharge du bouclier. Il ne raccourcit jamais la pause native de 20 s d'un bouclier cassé.
- **Canon à fragmentation** : 8 éclats dans un cône de 4°.

## Avaries

Au-dessus de 10 % de PV, un module achevé d'un vaisseau continue de marcher avec moins d'effet : par exemple 90 % à 70 % de PV, 70 % à 50 % de PV. À 10 % ou moins, il s'arrête.

## Coûts, PV et masses des blocs de l'addon

| Bloc | PV | Masse totale (kg) | Soudure (s) | Composants |
|---|---:|---:|---:|---|
| Mitrailleuse lourde | 661 | 1800 | 10 | 5 × plaque d'acier, 2 × composant de construction, 4 × petit tube d'acier, 1 × moteur, 1 × ordinateur |
| Canon automatique | 761 | 2200 | 12 | 5 × plaque d'acier, 3 × composant de construction, 1 × grand tube d'acier, 2 × petit tube d'acier, 2 × moteur, 1 × ordinateur |
| Canon ionique | 652 | 1500 | 12 | 4 × plaque d'acier, 3 × composant de construction, 2 × cellule énergétique, 1 × supraconducteur, 2 × ordinateur |
| Laser léger | 603 | 1200 | 10 | 4 × plaque d'acier, 2 × composant de construction, 1 × cellule énergétique, 1 × verre pare-balles, 1 × composant de détecteur, 3 × ordinateur |
| Plasma léger | 743 | 1600 | 12 | 3 × plaque d'acier, 2 × composant de construction, 4 × cellule énergétique, 1 × grand tube d'acier, 2 × supraconducteur, 3 × ordinateur |
| Plasma moyen | 1023 | 2200 | 16 | 6 × plaque d'acier, 3 × composant de construction, 3 × cellule énergétique, 1 × grand tube d'acier, 2 × supraconducteur, 3 × ordinateur |
| Lance-missiles léger | 621 | 1400 | 10 | 4 × plaque d'acier, 2 × composant de construction, 2 × grand tube d'acier, 1 × moteur, 1 × ordinateur |
| Canon d'artillerie explosive | 992 | 3000 | 16 | 7 × plaque d'acier, 3 × composant de construction, 2 × grand tube d'acier, 2 × moteur, 2 × ordinateur |
| Canon à fragmentation | 751 | 2200 | 12 | 5 × plaque d'acier, 3 × composant de construction, 1 × grand tube d'acier, 4 × petit tube d'acier, 1 × moteur, 1 × ordinateur |
| Canon EMP | 876 | 1800 | 16 | 3 × plaque d'acier, 2 × composant de construction, 3 × cellule énergétique, 1 × composant de détecteur, 2 × supraconducteur, 3 × composant de propulseur, 6 × ordinateur |
| Disrupteur | 906 | 1800 | 16 | 3 × plaque d'acier, 2 × composant de construction, 3 × cellule énergétique, 2 × composant de détecteur, 2 × supraconducteur, 3 × composant de propulseur, 6 × ordinateur |
| Tourelle anti-IEM | 350 | 1200 | 12 | 2 × plaque d'acier, 2 × composant de construction, 1 × petit tube d'acier, 1 × composant de détecteur, 1 × moteur, 5 × ordinateur |
| Canon lourd | 1491 | 7000 | 24 | 12 × plaque d'acier, 3 × composant de construction, 2 × grand tube d'acier, 2 × moteur, 1 × ordinateur |
| Canon ionique lourd | 1423 | 5500 | 24 | 10 × plaque d'acier, 3 × composant de construction, 3 × cellule énergétique, 3 × supraconducteur, 3 × ordinateur |
| Laser lourd | 1484 | 5000 | 24 | 10 × plaque d'acier, 3 × composant de construction, 3 × cellule énergétique, 2 × verre pare-balles, 2 × composant de détecteur, 1 × supraconducteur, 4 × ordinateur |
| Plasma lourd | 1634 | 6500 | 26 | 11 × plaque d'acier, 3 × composant de construction, 4 × cellule énergétique, 1 × grand tube d'acier, 3 × supraconducteur, 4 × ordinateur |
| Lance-missiles lourd | 1422 | 6000 | 24 | 11 × plaque d'acier, 3 × composant de construction, 2 × grand tube d'acier, 1 × grille métallique, 2 × moteur, 2 × ordinateur |
| Lance-torpilles | 1672 | 8000 | 28 | 12 × plaque d'acier, 3 × composant de construction, 4 × grand tube d'acier, 2 × grille métallique, 2 × moteur, 2 × ordinateur |
| Railgun | 2188 | 6000 | 30 | 7 × plaque d'acier, 4 × composant de construction, 8 × cellule énergétique, 3 × grand tube d'acier, 6 × supraconducteur, 6 × composant de propulseur, 8 × ordinateur |
| Répartiteur de puissance | 350 | 700 | 10 | 2 × plaque d'acier, 2 × composant de construction, 1 × grille métallique, 1 × cellule énergétique, 10 × ordinateur |
| Relais de délestage | 350 | 700 | 10 | 2 × plaque d'acier, 2 × composant de construction, 2 × petit tube d'acier, 1 × cellule énergétique, 1 × écran, 5 × ordinateur |
| Ordinateur de visée basique | 170 | 400 | 8 | 1 × composant de construction, 1 × composant de détecteur, 1 × écran, 5 × ordinateur, 1 × plaque d'acier |
| Ordinateur de visée avancé | 340 | 600 | 12 | 2 × plaque d'acier, 2 × composant de construction, 2 × composant de détecteur, 2 × écran, 10 × ordinateur |
| Ordinateur de visée militaire | 630 | 900 | 18 | 3 × plaque d'acier, 3 × composant de construction, 3 × composant de détecteur, 2 × supraconducteur, 2 × écran, 20 × ordinateur |

Ces coûts sont mes choix : le cahier des charges ne les fixait pas.

## Munitions

Fabriquées à l'assembleur de SpaceCraft. Une fabrication donne un objet, sauf la cartouche anti-IEM : quatre. La Gatling et le lance-missiles gardent leurs munitions natives.

| Munition | Arme | Tirs par objet |
|---|---|---:|
| Balles lourdes | Mitrailleuse lourde | 60 |
| Obus de canon automatique | Canon automatique | 35 |
| Obus lourd | Canon lourd | 1 |
| Cartouche à éclats | Canon à fragmentation | 1 |
| Obus perforant | Railgun | 1 |
| Obus explosif | Canon d'artillerie explosive | 1 |
| Missile léger | Lance-missiles léger | 1 |
| Missile lourd | Lance-missiles lourd | 1 |
| Torpille lourde | Lance-torpilles | 1 |
| Cartouche anti-IEM | Tourelle anti-IEM | 1 |

## Annexe A : PV réellement chargés

Relevé fait en jeu par l'essai `ListingGameTests`, avec SpaceCraft 0.4.0 ; les PV et les recettes de base sont inchangés en 0.4.1. Les cinq repères du cahier des charges sont exacts : Gatling fixe 531, lance-missiles 1×1×2 681, tourelle Gatling 861, tourelle lance-missiles 1 062, générateur de bouclier 8 548. Pour un bloc de plusieurs cases, la masse est donnée par case.

| Bloc | PV | Masse (kg) |
|---|---:|---:|
| `spacecraft:light_armor_block` | 200 | 500 |
| `spacecraft:heavy_armor_block` | 660 | 3300 |
| `spacecraft:light_armor_slope` | 100 | 300 |
| `spacecraft:light_armor_slope_1x1` | 100 | 260 |
| `spacecraft:light_armor_corner` | 100 | 80 |
| `spacecraft:light_armor_inv_corner` | 200 | 420 |
| `spacecraft:light_armor_half_block` | 100 | 250 |
| `spacecraft:light_armor_slope_2x1_base` | 200 | 380 |
| `spacecraft:light_armor_slope_2x1_tip` | 100 | 140 |
| `spacecraft:light_armor_corner_2x1_base` | 100 | 150 |
| `spacecraft:light_armor_corner_2x1_tip` | 100 | 20 |
| `spacecraft:light_armor_inv_corner_2x1_base` | 200 | 480 |
| `spacecraft:light_armor_inv_corner_2x1_tip` | 100 | 350 |
| `spacecraft:light_armor_sloped_corner` | 100 | 170 |
| `spacecraft:light_armor_inv_sloped_corner` | 100 | 330 |
| `spacecraft:heavy_armor_slope_1x1` | 330 | 1720 |
| `spacecraft:heavy_armor_corner` | 130 | 530 |
| `spacecraft:heavy_armor_inv_corner` | 560 | 2770 |
| `spacecraft:heavy_armor_half_block` | 330 | 1650 |
| `spacecraft:heavy_armor_slope_2x1_base` | 560 | 2510 |
| `spacecraft:heavy_armor_slope_2x1_tip` | 230 | 920 |
| `spacecraft:heavy_armor_corner_2x1_base` | 230 | 960 |
| `spacecraft:heavy_armor_corner_2x1_tip` | 130 | 140 |
| `spacecraft:heavy_armor_inv_corner_2x1_base` | 660 | 3160 |
| `spacecraft:heavy_armor_inv_corner_2x1_tip` | 430 | 2340 |
| `spacecraft:heavy_armor_sloped_corner` | 230 | 1100 |
| `spacecraft:heavy_armor_inv_sloped_corner` | 430 | 2200 |
| `spacecraft:window_block` | 135 | 400 |
| `spacecraft:window_slope_1x1` | 75 | 210 |
| `spacecraft:window_corner` | 75 | 60 |
| `spacecraft:window_inv_corner` | 135 | 340 |
| `spacecraft:window_half_block` | 75 | 200 |
| `spacecraft:window_slope_2x1_base` | 135 | 300 |
| `spacecraft:window_slope_2x1_tip` | 75 | 110 |
| `spacecraft:window_corner_2x1_base` | 75 | 120 |
| `spacecraft:window_corner_2x1_tip` | 75 | 20 |
| `spacecraft:window_inv_corner_2x1_base` | 135 | 380 |
| `spacecraft:window_inv_corner_2x1_tip` | 75 | 280 |
| `spacecraft:window_sloped_corner` | 75 | 130 |
| `spacecraft:window_inv_sloped_corner` | 75 | 270 |
| `spacecraft:survival_kit` | 155 | 1000 |
| `spacecraft:refinery` | 691 | 1000 |
| `spacecraft:assembler` | 576 | 1000 |
| `spacecraft:battery` | 125 | 1000 |
| `spacecraft:solar_panel` | 150 | 1000 |
| `spacecraft:advanced_battery` | 4888 | 1000 |
| `spacecraft:advanced_solar_panel` | 215 | 1000 |
| `spacecraft:small_cargo_container` | 166 | 1000 |
| `spacecraft:large_cargo_container` | 431 | 1000 |
| `spacecraft:conveyor_tube` | 60 | 200 |
| `spacecraft:conveyor_junction` | 160 | 450 |
| `spacecraft:conveyor_sorter` | 237 | 800 |
| `spacecraft:landing_gear` | 460 | 700 |
| `spacecraft:cockpit` | 436 | 200 |
| `spacecraft:passenger_cabin` | 445 | 167 |
| `spacecraft:pilot_seat` | 181 | 400 |
| `spacecraft:passenger_seat` | 190 | 300 |
| `spacecraft:atmospheric_thruster` | 730 | 1000 |
| `spacecraft:ion_thruster` | 800 | 750 |
| `spacecraft:large_atmospheric_thruster` | 3860 | 1031 |
| `spacecraft:large_ion_thruster` | 4900 | 617 |
| `spacecraft:gyroscope` | 751 | 1500 |
| `spacecraft:air_vent` | 602 | 1000 |
| `spacecraft:sliding_door` | 436 | 800 |
| `spacecraft:hangar_door` | 631 | 1500 |
| `spacecraft:hangar_shutter` | 961 | 2000 |
| `spacecraft:hangar_shutter_curtain` | 100 | 0 |
| `spacecraft:medical_room` | 200 | 1500 |
| `spacecraft:oxygen_hydrogen_generator` | 571 | 1500 |
| `spacecraft:oxygen_tank` | 551 | 2000 |
| `spacecraft:hydrogen_tank` | 641 | 2500 |
| `spacecraft:hydrogen_engine` | 591 | 2000 |
| `spacecraft:hydrogen_thruster` | 640 | 1000 |
| `spacecraft:large_hydrogen_thruster` | 3140 | 204 |
| `spacecraft:small_reactor` | 871 | 313 |
| `spacecraft:large_reactor` | 2162 | 333 |
| `spacecraft:gravity_generator` | 1831 | 2000 |
| `spacecraft:shield_generator` | 8548 | 4000 |
| `spacecraft:force_field_frame` | 306 | 300 |
| `spacecraft:beacon` | 451 | 800 |
| `spacecraft:antenna` | 616 | 1500 |
| `spacecraft:connector` | 562 | 1500 |
| `spacecraft:merge_block` | 601 | 1200 |
| `spacecraft:magnetic_plate` | 400 | 500 |
| `spacecraft:timer_block` | 106 | 300 |
| `spacecraft:sensor` | 136 | 300 |
| `spacecraft:event_controller` | 112 | 300 |
| `spacecraft:button_panel` | 81 | 200 |
| `spacecraft:interior_light` | 45 | 100 |
| `spacecraft:ship_drill` | 700 | 2500 |
| `spacecraft:ship_welder` | 601 | 1500 |
| `spacecraft:ship_grinder` | 640 | 1500 |
| `spacecraft:projector` | 562 | 1200 |
| `spacecraft:gatling_gun` | 531 | 1000 |
| `spacecraft:missile_launcher` | 621 | 1500 |
| `spacecraft:gatling_turret` | 601 | 2000 |
| `spacecraft:missile_turret` | 762 | 3000 |
| `spacecraft:rotor` | 601 | 1800 |
| `spacecraft:hinge` | 601 | 1500 |
| `spacecraft:piston` | 721 | 2000 |
| `spacecraft:rotor_head` | 230 | 600 |
| `spacecraft:hinge_head` | 230 | 600 |
| `spacecraft:piston_head` | 230 | 600 |
| `spacecraft:wheel_suspension_1x1` | 490 | 600 |
| `spacecraft:wheel_suspension_2x2` | 835 | 1600 |
| `spacecraft:wheel_suspension_3x3` | 1380 | 3600 |
| `spacecraft:programmable_block` | 467 | 800 |
| `spacecraft:screen_1x1` | 146 | 100 |
| `spacecraft:screen_2x1` | 246 | 100 |
| `spacecraft:screen_3x2` | 662 | 100 |
| `spacecraft:remote_control` | 195 | 140 |
| `spacecraft:camera` | 262 | 70 |
| `spacecraft:test_footprint` | 361 | 1000 |
| `spacecraft:solar_panel_4x2x1` | 150 | 125 |
| `spacecraft:advanced_solar_panel_4x2x1` | 215 | 125 |
| `spacecraft:large_cargo_container_3x3x3` | 1057 | 148 |
| `spacecraft:landing_gear_1x3x2` | 1360 | 333 |
| `spacecraft:medical_room_2x1x2` | 816 | 750 |
| `spacecraft:oxygen_hydrogen_generator_1x2x1` | 571 | 750 |
| `spacecraft:oxygen_tank_1x2x1` | 1102 | 2000 |
| `spacecraft:hydrogen_tank_1x2x1` | 1282 | 2500 |
| `spacecraft:hydrogen_engine_1x1x2` | 591 | 1000 |
| `spacecraft:beacon_1x2x1` | 1001 | 800 |
| `spacecraft:antenna_1x6x2` | 1166 | 250 |
| `spacecraft:ship_drill_1x1x3` | 2060 | 1667 |
| `spacecraft:ship_welder_1x1x2` | 601 | 750 |
| `spacecraft:ship_grinder_1x1x2` | 640 | 750 |
| `spacecraft:missile_launcher_1x1x2` | 681 | 750 |
| `spacecraft:gatling_turret_3x3x3` | 861 | 74 |
| `spacecraft:missile_turret_3x3x3` | 1062 | 111 |
| `spacecraft:piston_1x1x2` | 721 | 1000 |
| `spacecraft_combat:heavy_machinegun` | 661 | 900 |
| `spacecraft_combat:autocannon` | 761 | 1100 |
| `spacecraft_combat:heavy_cannon` | 1491 | 875 |
| `spacecraft_combat:flak` | 751 | 1100 |
| `spacecraft_combat:ion_cannon` | 652 | 750 |
| `spacecraft_combat:heavy_ion` | 1423 | 688 |
| `spacecraft_combat:light_plasma` | 743 | 800 |
| `spacecraft_combat:medium_plasma` | 1023 | 1100 |
| `spacecraft_combat:heavy_plasma` | 1634 | 813 |
| `spacecraft_combat:light_missile` | 621 | 700 |
| `spacecraft_combat:heavy_missile` | 1422 | 750 |
| `spacecraft_combat:torpedo` | 1672 | 1000 |
| `spacecraft_combat:artillery` | 992 | 1500 |
| `spacecraft_combat:railgun` | 2188 | 2000 |
| `spacecraft_combat:light_laser` | 603 | 600 |
| `spacecraft_combat:heavy_laser` | 1484 | 625 |
| `spacecraft_combat:emp_cannon` | 876 | 900 |
| `spacecraft_combat:disruptor` | 906 | 900 |
| `spacecraft_combat:anti_emp_turret` | 350 | 600 |
| `spacecraft_combat:power_distributor` | 350 | 350 |
| `spacecraft_combat:load_shedding_relay` | 350 | 700 |
| `spacecraft_combat:targeting_computer_basic` | 170 | 400 |
| `spacecraft_combat:targeting_computer_advanced` | 340 | 600 |
| `spacecraft_combat:targeting_computer_military` | 630 | 225 |
