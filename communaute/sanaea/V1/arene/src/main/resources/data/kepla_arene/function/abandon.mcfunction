tellraw @a[tag=combattant] {text:"Le combat est terminé.",color:"gray"}
kill @e[tag=ennemi]
scoreboard players set #etat pk_arene 0
tag @a remove combattant
