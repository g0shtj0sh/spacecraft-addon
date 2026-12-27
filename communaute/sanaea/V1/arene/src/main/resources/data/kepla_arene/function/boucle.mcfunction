schedule function kepla_arene:boucle 20t replace
scoreboard players enable @a arene
execute at @e[type=villager,tag=mangari_maitre] as @a[distance=..5,tag=!menu_vu] run function kepla_arene:menu
execute as @a[tag=menu_vu] at @s unless entity @e[type=villager,tag=mangari_maitre,distance=..10] run tag @s remove menu_vu
execute as @a[scores={arene=1..2}] at @s if score #etat pk_arene matches 0 run function kepla_arene:commencer
execute as @a[scores={arene=3},tag=combattant] run function kepla_arene:abandon
scoreboard players set @a arene 0
execute if score #etat pk_arene matches 1.. unless entity @e[type=player,tag=combattant] run function kepla_arene:abandon
execute if score #etat pk_arene matches 1 at @e[type=marker,tag=arene_centre] unless entity @a[tag=combattant,distance=..30] run function kepla_arene:abandon
execute if score #etat pk_arene matches 1.. at @a[tag=combattant] unless entity @e[tag=ennemi,distance=..120] run function kepla_arene:suite
