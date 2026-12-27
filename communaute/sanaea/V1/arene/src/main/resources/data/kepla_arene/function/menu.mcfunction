tag @s add menu_vu
tellraw @s {text:"Oko : Chez les Mangari, chaque combat nourrit le village. Veux-tu te mesurer à nous ?",color:"aqua"}
tellraw @s [{text:""},{text:"[Combat dans l'arène] ",color:"gold",click_event:{action:"run_command",command:"/trigger arene set 1"}},{text:"[Duel aérien ou spatial] ",color:"light_purple",click_event:{action:"run_command",command:"/trigger arene set 2"}},{text:"[Abandonner] ",color:"gray",click_event:{action:"run_command",command:"/trigger arene set 3"}}]
