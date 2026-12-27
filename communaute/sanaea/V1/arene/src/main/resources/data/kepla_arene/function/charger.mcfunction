scoreboard objectives add arene trigger
scoreboard objectives add pk_arene dummy
scoreboard players set #etat pk_arene 0
tag @a remove combattant
kill @e[tag=ennemi]
schedule function kepla_arene:boucle 20t replace
