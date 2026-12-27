execute if score @s arene matches 1 unless entity @e[type=marker,tag=arene_centre,distance=..40] run return run tellraw @s {text:"Rejoins Oko pour combattre dans l'arène.",color:"red"}
tag @s add combattant
execute store result score #etat pk_arene run scoreboard players get @s arene
scoreboard players set #vague pk_arene 0
execute if score #etat pk_arene matches 1 at @e[type=marker,tag=arene_centre,limit=1,sort=nearest] run tp @s ~ ~ ~8 180 0
function kepla_arene:suite
