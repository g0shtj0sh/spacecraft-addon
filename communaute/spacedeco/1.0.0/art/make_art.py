"""Dessine et génère les ressources du champ de force. À lancer depuis Code/spacedeco."""
import json, math, os, random, sys
from PIL import Image
A='src/main/resources/assets/spacedeco/'; D='src/main/resources/data/'
for d in ('blockstates','items','lang','models/block','textures/block','textures/block/frame'): os.makedirs(A+d,exist_ok=True)
def dump(p,o):
    os.makedirs(os.path.dirname(p),exist_ok=True); json.dump(o,open(p,'w',encoding='utf-8'),indent=1,ensure_ascii=False)

# ---------------------------------------------------------------- textures
sys.path.insert(0,'art'); import cadre
cadre.save(A+'textures/block/')
# Le voile : une teinte unie, à peine bleutée. Les reflets sont dessinés par-dessus (CrossingEffect), sans motif répété.
im=Image.new('RGBA',(16,16),(120,190,255,30))
im.save(A+'textures/block/force_field.png')
# Le reflet au repos : des nappes en trois niveaux, qui raccordent bord à bord (16 blocs, 8 cases par bloc).
os.makedirs(A+'textures/effect',exist_ok=True)
N=128; T=2*math.pi/N; im=Image.new('RGBA',(N,N),(255,255,255,0)); px=im.load(); rnd=random.Random(5)
waves=[(rnd.choice((-1,1))*rnd.randint(1,3),rnd.randint(1,3),rnd.random()*6.28) for _ in range(6)]+[(rnd.choice((-1,1))*rnd.randint(3,6),rnd.randint(2,6),rnd.random()*6.28) for _ in range(4)]
for y in range(N):
    for x in range(N):
        v=sum((1 if i<6 else .45)*math.sin((a*x+b*y)*T+c) for i,(a,b,c) in enumerate(waves))/3.0
        px[x,y]=(255,255,255,255 if v>.72 else 130 if v>.35 else 0)
im.save(A+'textures/effect/veil.png')

# ---------------------------------------------------------------- modèles
M='spacedeco:block/'
for k in('','_partial'):
    dump(A+f'models/block/force_field_frame{k}.json',{'parent':'minecraft:block/cube_all','textures':{'all':M+'force_field_frame'+k}})
DIRS=dict(down=(1,-1),up=(1,1),north=(2,-1),south=(2,1),west=(0,-1),east=(0,1))
ORDER=['down','up','north','south','west','east']; AX='xyz'
TANGENT={0:(2,1),1:(0,2),2:(0,1)}  # axes de l'image (u, v) sur une face, selon sa normale
def clamp(v): return max(0,min(16,v))
def box(lo,hi,run=None,skip=(),glow=True):
    """Un morceau de tube. run : l'axe où file la lumière (None : le nœud)."""
    f={}
    for n,(ax,s) in DIRS.items():
        if n in skip: continue
        u,v=TANGENT[ax]
        if run is None:
            f[n]={'uv':[clamp(lo[u]),clamp(lo[v]),clamp(hi[u]),clamp(hi[v])] if hi[u]-lo[u]==6==hi[v]-lo[v] else [0,5,6,6],'texture':'#n' if hi[u]-lo[u]==6==hi[v]-lo[v] else '#t'}
        elif ax==run: f[n]={'uv':[5,5,11,11],'texture':'#n'}
        else:
            c=v if u==run else u
            across=[lo[c],hi[c]] if (lo[c],hi[c])==(5,11) else [5,6]
            f[n]={'uv':[clamp(lo[run]),across[0],clamp(hi[run]),across[1]],'texture':'#t'}
            if v==run: f[n]['rotation']=90
    e={'from':lo,'to':hi,'faces':f}
    if glow: e.update(shade=False,light_emission=15)
    return e
def neon_model(els,o=''):
    return {'ambientocclusion':False,'textures':{'n':M+'force_field_neon'+o,'t':M+'force_field_tube'+o,'particle':M+'force_field_neon'},'elements':els}
def hub(ax,on,run=None):
    lo,hi=[5]*3,[11]*3; lo[ax],hi[ax]=-1,17; return box(lo,hi,run,glow=on)
def arm(ax,d,on):
    da,s=DIRS[d]; lo,hi=[5]*3,[11]*3; lo[ax],hi[ax]=-1,17
    lo[da],hi[da]=(11,16) if s>0 else (0,5)
    opp={'down':'up','up':'down','north':'south','south':'north','west':'east','east':'west'}[d]
    return box(lo,hi,da,skip=(d,opp),glow=on)
def strip(ax,d,on):
    da,s=DIRS[d]; lo,hi=[0]*3,[16]*3; lo[ax],hi[ax]=5,11
    lo[da],hi[da]=(16,17) if s>0 else (-1,0)
    return box(lo,hi,3-ax-da,glow=on)
parts=[{'when':{'build_stage':'frame'},'apply':{'model':'spacecraft:block/construction_frame'}}]
parts.append({'when':{'build_stage':'partial'},'apply':{'model':M+'force_field_frame_partial'}})
# Textures connectées : le haut et la droite de l'image sur chaque face, et une face par combinaison de voisins reliés.
FACE={'north':('up','west'),'south':('up','east'),'west':('up','south'),'east':('up','north'),'up':('north','east'),'down':('south','east')}
OPP={'down':'up','up':'down','north':'south','south':'north','west':'east','east':'west'}
def mask(face,linked):
    t,r_=FACE[face]; return sum(b for b,d in((cadre.T,t),(cadre.R,r_),(cadre.B,OPP[t]),(cadre.L,OPP[r_])) if d in linked)
def plate(name,faces,damaged):
    dump(A+f'models/block/frame/{name}.json',{'parent':'minecraft:block/block','textures':dict({'particle':M+'force_field_frame'},**{f:M+f'frame/{t}'+('_damaged' if damaged else '') for f,t in faces.items()}),
        'elements':[{'from':[0,0,0],'to':[16,16,16],'faces':{f:{'uv':[0,0,16,16],'texture':'#'+f,'cullface':f} for f in faces}}]})
    return M+'frame/'+name
for stage in('complete','damaged'):
    q='_damaged' if stage=='damaged' else ''
    for ax in range(3):
        sides=[d for d in ORDER if DIRS[d][0]!=ax]; W={'build_stage':stage,'axis':AX[ax]}
        ends=[d for d in ORDER if DIRS[d][0]==ax]
        for bits in range(16):
            linked=[d for i,d in enumerate(sides) if bits>>i&1]
            parts.append({'when':dict(W,**{f'link_{i}':str(d in linked).lower() for i,d in enumerate(sides)}),
                'apply':{'model':plate(f'{AX[ax]}_{bits:02d}{q}',{f:f'f{mask(f,linked):02d}' for f in ends},q)}})
        for d in sides:
            run=[e for e in sides if DIRS[e][0]!=DIRS[d][0]]; band='v' if FACE[d][0] in run or OPP[FACE[d][0]] in run else 'h'
            for bits in range(4):
                linked=[e for i,e in enumerate(run) if bits>>i&1]
                parts.append({'when':dict(W,**{f'link_{sides.index(e)}':str(e in linked).lower() for e in run}),
                    'apply':{'model':plate(f'{AX[ax]}_{d}_{bits}{q}',{d:f'{band}{mask(d,linked):02d}'},q)}})
for ax in range(3):
    sides=[d for d in ORDER if DIRS[d][0]!=ax]
    for s,stage in(('','complete'),('_broken','damaged'),('_off','complete|damaged')):
        on=s!='_off'; W={'build_stage':stage,'axis':AX[ax],'lit':str(on).lower()}
        n=f'force_field_neon_{AX[ax]}'
        # Le centre : une ligne droite si seuls les deux voisins opposés sont reliés, sinon un nœud.
        node=[]
        for bits in range(16):
            on4=[bits>>i&1 for i in range(4)]; when=dict(W,**{f'link_{i}':str(bool(b)).lower() for i,b in enumerate(on4)})
            if on4 in([1,1,0,0],[0,0,1,1]):
                run=DIRS[sides[on4.index(1)]][0]; m=f'{n}_line_{AX[run]}{s}'
                dump(A+f'models/block/{m}.json',neon_model([hub(ax,on,run)],s)); parts.append({'when':when,'apply':{'model':M+m}})
            else: node.append(when)
        dump(A+f'models/block/{n}_hub{s}.json',neon_model([hub(ax,on)],s)); parts.append({'when':{'OR':node},'apply':{'model':M+f'{n}_hub{s}'}})
        for i,d in enumerate(sides):
            for kind,fn,link in(('arm',arm,'true'),('strip',strip,'false')):
                dump(A+f'models/block/{n}_{kind}_{d}{s}.json',neon_model([fn(ax,d,on)],s))
                parts.append({'when':dict(W,**{f'link_{i}':link}),'apply':{'model':M+f'{n}_{kind}_{d}{s}'}})
    lo,hi=[0]*3,[16]*3; lo[ax]=hi[ax]=8
    two={0:('west','east'),1:('down','up'),2:('north','south')}[ax]
    dump(A+f'models/block/force_field_{AX[ax]}.json',{'ambientocclusion':False,
        'textures':{'veil':{'sprite':M+'force_field','force_translucent':True},'particle':M+'force_field_neon'},
        'elements':[{'from':lo,'to':hi,'shade':False,'light_emission':15,'faces':{d:{'uv':[0,0,16,16],'texture':'#veil'} for d in two}}]})
dump(A+'blockstates/force_field_frame.json',{'multipart':parts})
dump(A+'blockstates/force_field.json',{'variants':{f'axis={a}':{'model':M+f'force_field_{a}'} for a in AX}})
item=neon_model([hub(2,True,0),arm(2,'west',True),arm(2,'east',True),strip(2,'up',True),strip(2,'down',True)])
item['parent']='minecraft:block/block'; item['textures']['all']=M+'force_field_frame'
item['elements'].insert(0,{'from':[0,0,0],'to':[16,16,16],'faces':{d:{'texture':'#all'} for d in DIRS}})
dump(A+'models/block/force_field_frame_item.json',item)
dump(A+'items/force_field_frame.json',{'model':{'type':'minecraft:model','model':M+'force_field_frame_item'}})

# ---------------------------------------------------------------- textes et étiquettes
dump(A+'lang/fr_fr.json',{
 'block.spacedeco.force_field_frame':'Cadre de champ de force',
 'block.spacedeco.force_field_frame.desc':"À poser tout autour d'un passage : le champ garde l'air et laisse passer joueurs et vaisseaux.",
 'block.spacedeco.force_field':'Champ de force',
 'message.spacedeco.field.on':'Champ de force allumé (%s kW)',
 'message.spacedeco.field.off':"Champ de force coupé : l'air peut sortir",
 'message.spacedeco.field.no_power':"Pas assez d'électricité : ce champ demande %s kW",
 'message.spacedeco.field.open':"Cadre incomplet : fais tout le tour du passage avec ce bloc",
 'message.spacedeco.field.blocked':'Un bloc gêne en %s %s %s : le tour doit être fait seulement de blocs de cadre'})
dump(A+'lang/en_us.json',{
 'block.spacedeco.force_field_frame':'Force Field Frame',
 'block.spacedeco.force_field_frame.desc':'Place it all around an opening: the field holds the air and lets players and ships through.',
 'block.spacedeco.force_field':'Force Field',
 'message.spacedeco.field.on':'Force field on (%s kW)',
 'message.spacedeco.field.off':'Force field off: air can escape',
 'message.spacedeco.field.no_power':'Not enough power: this field needs %s kW',
 'message.spacedeco.field.open':'Incomplete frame: go all the way around the opening with this block',
 'message.spacedeco.field.blocked':'A block is in the way at %s %s %s: the outline must only be made of frame blocks'})
for t in('minecraft/tags/block/mineable/pickaxe','spacecraft/tags/block/grid_member'): dump(D+t+'.json',{'values':['spacedeco:force_field_frame']})
print('ok',len(parts),'parties')
