import json,math,zipfile,re
NS='kepla_arene'; fn={}; L=[]
def fill(x1,y1,z1,x2,y2,z2,b,extra=''): L.append(f"fill ~{x1} ~{y1} ~{z1} ~{x2} ~{y2} ~{z2} {b}{extra}")
def sb(x,y,z,b): L.append(f"setblock ~{x} ~{y} ~{z} {b}")
def disc(r0,r1,y1,y2,b):
    for x in range(-r1,r1+1):
        zs=[z for z in range(-r1,r1+1) if r0<=math.hypot(x,z)<r1+.5]
        run=[]
        for z in zs+[99]:
            if run and z!=run[-1]+1: fill(x,y1,run[0],x,y2,run[-1],b); run=[]
            if z!=99: run.append(z)
disc(0,19,0,12,'air'); disc(0,19,-4,-2,'mud_bricks'); disc(0,13,-1,-1,'sand')
disc(14,19,-1,-1,'mangrove_planks')
# mur et gradins (entrée au sud)
disc(14,14,0,2,'mud_bricks')
for r in (16,17,18): disc(r,r,0,r-14,'jungle_planks')
for i in range(12):
    a=i*math.pi/6; x,z=round(19*math.cos(a)),round(19*math.sin(a))
    fill(x,0,z,x,7,z,'mangrove_log'); sb(x,8,z,'ochre_froglight')
    fill(x-1,9,z-1,x+1,9,z+1,'mangrove_leaves[persistent=true]')
fill(-2,0,13,2,4,19,'air'); fill(-2,-1,13,2,-1,19,'mud_bricks')
for x in (-9,9):
    for z in (-9,9): sb(x,-1,z,'sea_lantern')
# village sur pilotis autour de l'arène
for cx,cz in ((-28,0),(28,0),(0,-28),(20,22)):
    fill(cx-4,0,cz-4,cx+4,9,cz+4,'air')
    for dx in (-3,3):
        for dz in (-3,3): fill(cx+dx,-7,cz+dz,cx+dx,0,cz+dz,'mangrove_roots'); fill(cx+dx,1,cz+dz,cx+dx,4,cz+dz,'mangrove_log')
    fill(cx-3,0,cz-3,cx+3,0,cz+3,'jungle_planks')
    for k in range(4): fill(cx-4+k,5+k,cz-4+k,cx+4-k,5+k,cz+4-k,'mangrove_leaves[persistent=true]')
    sb(cx,4,cz,'lantern[hanging=true]'); sb(cx,3,cz,'air'); sb(cx-2,1,cz-2,'barrel')
def villager(x,y,z,name,prof,extra='',tags=''):
    return (f'summon villager ~{x} ~{y} ~{z} {{Tags:["mangari"{tags}],CustomName:{{text:"{name}",color:"aqua"}},CustomNameVisible:1b,PersistenceRequired:1b,Invulnerable:1b,'
            f'VillagerData:{{type:"minecraft:jungle",profession:"minecraft:{prof}",level:5}},Xp:250{extra}}}')
def offers(*o): return ',Offers:{Recipes:['+','.join(f'{{buy:{{id:"minecraft:emerald",count:{p}}},sell:{{id:"minecraft:{i}",count:{c}}},maxUses:9999,rewardExp:0b}}' for p,i,c in o)+']}'
L.append('kill @e[type=villager,tag=mangari,distance=..60]'); L.append('kill @e[type=marker,tag=arene_centre,distance=..60]')
L.append('summon marker ~ ~ ~ {Tags:["arene_centre"]}')
L.append(villager(0,0,21,"Oko, maître de l'arène",'cartographer',',NoAI:1b',',"mangari_maitre"'))
L.append(villager(-28,1,0,"Sela, armurière",'armorer',',NoAI:1b'+offers((4,'iron_sword',1),(8,'iron_chestplate',1),(6,'shield',1))))
L.append(villager(28,1,0,"Tami, cuisinier",'butcher',',NoAI:1b'+offers((1,'cooked_cod',8),(3,'golden_apple',1))))
L.append(villager(0,1,-28,"Nalu, archère",'fletcher',',NoAI:1b'+offers((3,'bow',1),(2,'arrow',32))))
L.append(villager(20,1,22,"Iri, pêcheuse",'fisherman',',NoAI:1b'+offers((3,'fishing_rod',1))))
L.append('tellraw @a[distance=..40] {text:"L\'arène des Mangari est construite. Allez voir Oko à l\'entrée.",color:"gold"}')
fn['construire']=L
# combat
D='DeathLootTable:"minecraft:empty",PersistenceRequired:1b'
def mob(t,name,pos,color=None,extra=''):
    eq=''
    if color:
        eq=',equipment:{'+','.join(f'{s}:{{id:"minecraft:leather_{p}",components:{{"minecraft:dyed_color":{color}}}}}' for s,p in (("head","helmet"),("chest","chestplate"),("legs","leggings"),("feet","boots")))
        if t=='husk': eq+=',mainhand:{id:"minecraft:stone_sword"}'
        if t=='skeleton': eq+=',mainhand:{id:"minecraft:bow"}'
        eq+='},drop_chances:{head:0.0f,chest:0.0f,legs:0.0f,feet:0.0f,mainhand:0.0f}'
    return f'summon {t} {pos} {{Tags:["ennemi"],CustomName:{{text:"{name}"}},{D}{eq}{extra}}}'
T,R,G=2003570,9127187,4161095
arene={1:[mob('husk','Gladiateur Mangari',p,T) for p in ('~-7 ~ ~','~7 ~ ~','~ ~ ~-8')],
 2:[mob('skeleton','Archère Mangari',p,G) for p in ('~-8 ~ ~-6','~8 ~ ~-6')]+[mob('husk','Gladiateur Mangari',p,T) for p in ('~-6 ~ ~5','~6 ~ ~5')],
 3:[mob('husk','Kaimo, champion',"~ ~ ~-8",R,',attributes:[{id:"minecraft:scale",base:1.6},{id:"minecraft:max_health",base:80.0}],Health:80f')]+[mob('skeleton','Archère Mangari',p,G) for p in ('~-9 ~ ~','~9 ~ ~')]}
F='active_effects:[{id:"minecraft:fire_resistance",duration:-1}]'
air={1:[mob('phantom','Raie céleste',p,extra=','+F) for p in ('~12 ~12 ~','~-12 ~14 ~','~ ~16 ~12')],
 2:[mob('phantom','Raie céleste',p,extra=',size:3,'+F) for p in ('~14 ~10 ~10','~-14 ~10 ~-10')]+[mob('ghast','Méduse du ciel','~ ~15 ~28')],
 3:[mob('ghast','Léviathan des nuages',p) for p in ('~30 ~12 ~','~-30 ~12 ~')]+[mob('phantom','Raie céleste','~ ~20 ~',extra=',size:6,'+F)]}
for k,w in arene.items(): fn[f'arene_{k}']=w
for k,w in air.items(): fn[f'air_{k}']=w
O='pk_arene'
fn['charger']=[f'scoreboard objectives add arene trigger',f'scoreboard objectives add {O} dummy',f'scoreboard players set #etat {O} 0',
 'tag @a remove combattant','kill @e[tag=ennemi]',f'schedule function {NS}:boucle 20t replace']
def btn(t,v,c): return f'{{text:"[{t}] ",color:"{c}",click_event:{{action:"run_command",command:"/trigger arene set {v}"}}}}'
fn['menu']=['tag @s add menu_vu',
 'tellraw @s {text:"Oko : Chez les Mangari, chaque combat nourrit le village. Veux-tu te mesurer à nous ?",color:"aqua"}',
 'tellraw @s [{text:""},'+btn("Combat dans l\'arène",1,"gold")+','+btn("Duel aérien ou spatial",2,"light_purple")+','+btn("Abandonner",3,"gray")+']']
fn['boucle']=[f'schedule function {NS}:boucle 20t replace','scoreboard players enable @a arene',
 f'execute at @e[type=villager,tag=mangari_maitre] as @a[distance=..5,tag=!menu_vu] run function {NS}:menu',
 f'execute as @a[tag=menu_vu] at @s unless entity @e[type=villager,tag=mangari_maitre,distance=..10] run tag @s remove menu_vu',
 f'execute as @a[scores={{arene=1..2}}] at @s if score #etat {O} matches 0 run function {NS}:commencer',
 f'execute as @a[scores={{arene=3}},tag=combattant] run function {NS}:abandon',
 'scoreboard players set @a arene 0',
 # victoire de vague, puis abandon si le combattant est mort ou parti
 f'execute if score #etat {O} matches 1.. unless entity @e[type=player,tag=combattant] run function {NS}:abandon',
 f'execute if score #etat {O} matches 1 at @e[type=marker,tag=arene_centre] unless entity @a[tag=combattant,distance=..30] run function {NS}:abandon',
 f'execute if score #etat {O} matches 1.. at @a[tag=combattant] unless entity @e[tag=ennemi,distance=..120] run function {NS}:suite']
fn['commencer']=[
 f'execute if score @s arene matches 1 unless entity @e[type=marker,tag=arene_centre,distance=..40] run return run tellraw @s {{text:"Rejoins Oko pour combattre dans l\'arène.",color:"red"}}',
 'tag @s add combattant',f'execute store result score #etat {O} run scoreboard players get @s arene',f'scoreboard players set #vague {O} 0',
 f'execute if score #etat {O} matches 1 at @e[type=marker,tag=arene_centre,limit=1,sort=nearest] run tp @s ~ ~ ~8 180 0',
 f'function {NS}:suite']
s=[f'scoreboard players add #vague {O} 1',f'execute if score #vague {O} matches 4 run return run function {NS}:victoire',
 'title @a[tag=combattant] actionbar {text:"Nouvelle vague !",color:"gold"}']
for k in (1,2,3):
    s.append(f'execute if score #etat {O} matches 1 if score #vague {O} matches {k} at @e[type=marker,tag=arene_centre,limit=1] run function {NS}:arene_{k}')
    s.append(f'execute if score #etat {O} matches 2 if score #vague {O} matches {k} at @a[tag=combattant,limit=1] run function {NS}:air_{k}')
fn['suite']=s
fin=['kill @e[tag=ennemi]',f'scoreboard players set #etat {O} 0','tag @a remove combattant']
fn['victoire']=['title @a[tag=combattant] title {text:"Victoire !",color:"gold"}','give @a[tag=combattant] emerald 12',
 'tellraw @a[tag=combattant] {text:"Oko : Les Mangari chanteront ton nom. Voici ta part.",color:"aqua"}']+fin
fn['abandon']=['tellraw @a[tag=combattant] {text:"Le combat est terminé.",color:"gray"}']+fin
files={"fabric.mod.json":json.dumps({"schemaVersion":1,"id":NS,"version":"1.0.0","name":"Arène des Mangari","environment":"*","depends":{"minecraft":"~26.2","fabric-api":"*","kepla":"*"}}),
 "data/minecraft/tags/function/load.json":json.dumps({"values":[NS+":charger"]})}
for n,l in fn.items(): files[f"data/{NS}/function/{n}.mcfunction"]="\n".join(l)+"\n"
with zipfile.ZipFile('/mnt/user-data/outputs/kepla-arene-1.0.0.jar','w',zipfile.ZIP_DEFLATED) as z:
    for n,t in files.items(): z.writestr(n,t)
j=zipfile.ZipFile('/mnt/user-data/uploads/26_2.jar'); names=set(j.namelist())
used={re.sub(r'\[.*','',l.split()[7]) for l in L if l.startswith('fill')}|{re.sub(r'\[.*','',l.split()[4]) for l in L if l.startswith('setblock')}
print(len(L),[b for b in used if f'assets/minecraft/blockstates/{b}.json' not in names])
