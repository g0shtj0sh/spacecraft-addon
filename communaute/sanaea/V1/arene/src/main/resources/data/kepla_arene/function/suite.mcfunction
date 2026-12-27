scoreboard players add #vague pk_arene 1
execute if score #vague pk_arene matches 4 run return run function kepla_arene:victoire
title @a[tag=combattant] actionbar {text:"Nouvelle vague !",color:"gold"}
execute if score #etat pk_arene matches 1 if score #vague pk_arene matches 1 at @e[type=marker,tag=arene_centre,limit=1] run function kepla_arene:arene_1
execute if score #etat pk_arene matches 2 if score #vague pk_arene matches 1 at @a[tag=combattant,limit=1] run function kepla_arene:air_1
execute if score #etat pk_arene matches 1 if score #vague pk_arene matches 2 at @e[type=marker,tag=arene_centre,limit=1] run function kepla_arene:arene_2
execute if score #etat pk_arene matches 2 if score #vague pk_arene matches 2 at @a[tag=combattant,limit=1] run function kepla_arene:air_2
execute if score #etat pk_arene matches 1 if score #vague pk_arene matches 3 at @e[type=marker,tag=arene_centre,limit=1] run function kepla_arene:arene_3
execute if score #etat pk_arene matches 2 if score #vague pk_arene matches 3 at @a[tag=combattant,limit=1] run function kepla_arene:air_3
