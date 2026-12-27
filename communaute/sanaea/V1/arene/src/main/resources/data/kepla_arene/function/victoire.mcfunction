title @a[tag=combattant] title {text:"Victoire !",color:"gold"}
give @a[tag=combattant] emerald 12
tellraw @a[tag=combattant] {text:"Oko : Les Mangari chanteront ton nom. Voici ta part.",color:"aqua"}
kill @e[tag=ennemi]
scoreboard players set #etat pk_arene 0
tag @a remove combattant
