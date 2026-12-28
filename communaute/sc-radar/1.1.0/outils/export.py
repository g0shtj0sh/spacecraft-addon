"""Sort le radar au format de Minecraft : une case = un modele, la tete a part, trois etats de texture, l'objet et le blockstate."""
import json,os,sys,math,itertools; from kit import *; import modeles
A='../src/main/resources/assets/spaceradar/'; NS='spaceradar:'; EPS=1e-6
os.makedirs(A+'models/block',exist_ok=True); os.makedirs(A+'textures/block',exist_ok=True); os.makedirs(A+'blockstates',exist_ok=True); os.makedirs(A+'items',exist_ok=True); os.makedirs(A+'models/item',exist_ok=True)
m=modeles.radar(0.); TETE=np.array((0,1.375,.125)); FACE=dict(n='north',s='south',w='west',e='east',u='up',d='down')
class B:                                        # une boite : centre, rotation, taille, faces {cote: image (h,w,4)}
    def __init__(s,O,R,t,F): s.O,s.R,s.t,s.F=O,R,t,F
def boites(groupe):
    o=[]
    for i,(O,R,t,os_) in enumerate(m.bx):
        if (os_=='socle')!=(groupe=='socle'): continue
        F={f['n']:np.dstack([f['c'],f['e']]) for f in m.f if f['b']==i}; o.append(B(O.copy(),R,t.copy(),F))
    return o
def dedans(P,b): q=(P-b.O)@b.R; return (np.abs(q)<=b.t/2+1e-4).all(1)
def cache(L,sol=True):                          # retire les faces entierement recouvertes par une autre piece
    n=0
    for i,b in enumerate(L):
        for k in list(b.F):
            a,u,v=(np.array(z,float) for z in FN[k]); g=np.linspace(.02,.98,9); nr=-np.cross(v,u) if False else np.cross(u,v); nr=nr/np.linalg.norm(nr); c=(a+u*.5+v*.5-.5)
            if nr@c<0: nr=-nr
            P=np.array([((a+u*x+v*y)-.5)*b.t+nr*.004 for x in g for y in g])@b.R.T+b.O; z=np.zeros(len(P),bool)
            for j,o in enumerate(L):
                if j!=i: z|=dedans(P,o)
            if z.all(): del b.F[k]; n+=1
    return n
def coupe(b,ax,v):                              # coupe une boite droite sur un plan de la grille
    lo,hi=b.O[ax]-b.t[ax]/2,b.O[ax]+b.t[ax]/2
    if not (lo<v-EPS and hi>v+EPS): return [b]
    o=[]
    for a,c in ((lo,v),(v,hi)):
        O,t=b.O.copy(),b.t.copy(); O[ax]=(a+c)/2; t[ax]=c-a; F={}
        for k,im in b.F.items():
            A0,u,w=(np.array(z,float) for z in FN[k])
            if u[ax]==0 and w[ax]==0:
                if (A0[ax]==0)==(a==lo): F[k]=im
                continue
            d=u if u[ax] else w; f0,f1=(a-lo)/(hi-lo),(c-lo)/(hi-lo)
            if d[ax]<0: f0,f1=1-f1,1-f0
            n=im.shape[1 if u[ax] else 0]; i0,i1=int(round(f0*n)),int(round(f1*n)); F[k]=im[:,i0:i1] if u[ax] else im[i0:i1]
        o.append(B(O,b.R,t,F))
    return o
def angles(R): y=-math.asin(max(-1,min(1,R[2,0]))); return [math.degrees(v) for v in (math.atan2(R[2,1],R[2,2]),y,math.atan2(R[1,0],R[0,0]))]
class Planche:
    def __init__(s,W): s.W=W; s.im={}; s.pos={}
    def ajoute(s,im): k=(im.shape,(im*255).astype(np.uint8).tobytes()); s.im.setdefault(k,im); return k
    def range(s):
        x=y=h=0
        for k,im in sorted(s.im.items(),key=lambda e:(-e[1].shape[0],-e[1].shape[1])):
            H,W=im.shape[0]+2,im.shape[1]+2
            if x+W>s.W: x=0; y+=h; h=0
            s.pos[k]=(x+1,y+1); x+=W; h=max(h,H)
        s.H=1
        while s.H<y+h: s.H*=2
        s.plein=y+h; T=np.zeros((s.H,s.W,4)); T[...,:3]=rgb('55585f')
        for k,im in s.im.items():
            x,y=s.pos[k]; T[y-1:y+im.shape[0]+1,x-1:x+im.shape[1]+1]=np.pad(im,((1,1),(1,1),(0,0)),'edge')
        return T
def r4(v): v=round(float(v),4); return int(v) if v==int(v) else v
def elements(L,pl,tex,dec,ech=1.,cases=None):
    E=[]
    for b in L:
        c=(b.O*ech+dec)*16; t=b.t*ech*8; lu={k:(im[...,3]>.5).mean()>.4 for k,im in b.F.items()}
        for g in (False,True):
            F={}
            for k,im in b.F.items():
                if lu[k]!=g: continue
                x,y=pl.pos[pl.ajoute(im)]; W,H=pl.W,pl.H; h,w=im.shape[:2]; F[FACE[k]]=dict(uv=[r4(x*16/W),r4(y*16/H),r4((x+w)*16/W),r4((y+h)*16/H)],texture=tex)
                if cases and np.allclose(b.R,np.eye(3)):
                    a,u,v=FN[k]; ax=[i for i in range(3) if u[i]==0 and v[i]==0][0]; p=c[ax]+(t[ax] if a[ax] else -t[ax])
                    if abs(p-(16 if a[ax] else 0))<1e-3: F[FACE[k]]['cullface']=FACE[k]
            if not F: continue
            e={'from':[r4(v) for v in c-t],'to':[r4(v) for v in c+t]}
            if not np.allclose(b.R,np.eye(3)):
                x,y,z=angles(b.R); e['rotation']=dict(origin=[r4(v) for v in c],x=r4(x),y=r4(y),z=r4(z))
            if g: e['shade']=False; e['light_emission']=15
            e['faces']=F; E.append(e)
    return E
def ecrit(p,o): open(A+p,'w',encoding='utf-8',newline='\n').write(json.dumps(o,separators=(',',':')))
def textures(T,nom):
    c=T[...,:3]; e=T[...,3:]>.5; g=np.random.default_rng(3); H,W=c.shape[:2]; y,x=np.mgrid[0:H,0:W]; n=np.kron(g.random((H//4,W//4)),np.ones((4,4)))[...,None]*.6+np.kron(g.random((H//2,W//2)),np.ones((2,2)))[...,None]*.4
    f=lambda a,p: Image.fromarray((np.clip(a,0,1)*255).astype(np.uint8)).save(A+f'textures/block/{p}.png')
    f(c,nom); gr=c.mean(-1,keepdims=True); f(np.where(n>.62,c*.28,np.where(n>.5,c*.55,c*.82*(1-.25*e))),nom+'_damaged'); f((gr*.55+c*.10+.10)*(1-.35*e)*(.94+.1*n),nom+'_partial'); f(np.where(e,c*.16+.03,c),nom+'_off')
print('boites',len(m.bx),'socle',len(boites('socle')))
S=boites('socle'); T=boites('tete'); q0=sum(len(b.F) for b in S+T); n=cache(S)+cache(T)
for b in S: b.O=b.O+np.array((1,0,1))
for ax in range(3):
    S=[c for b in S for c in (coupe(b,ax,1.) if np.allclose(b.R,np.eye(3)) else [b])]
for b in T: b.O=b.O-TETE
P=[np.array([[ (np.array(z)-.5)*b.t for z in itertools.product((0,1),repeat=3)]])[0]@b.R.T+b.O for b in S]; print('socle de',np.vstack(P).min(0).round(3),'a',np.vstack(P).max(0).round(3))
P=np.vstack([np.array([(np.array(z)-.5)*b.t for z in itertools.product((0,1),repeat=3)])@b.R.T+b.O for b in T]); print('tete rayon',np.hypot(P[:,0],P[:,2]).max().round(3),'haut',(P[:,1].min()+1.375).round(3),(P[:,1].max()+1.375).round(3)); print('faces',q0,'dont cachees',n)
ps,pt=Planche(256),Planche(256)
for b in S: [ps.ajoute(i) for i in b.F.values()]
for b in T: [pt.ajoute(i) for i in b.F.values()]
Ts,Tt=ps.range(),pt.range(); print('planches',ps.W,ps.H,ps.plein,pt.W,pt.H,pt.plein); textures(Ts,'radar_base'); textures(Tt,'radar_head')
def etats(nom,E,tex,gui=None):
    base=dict(textures={'particle':NS+'block/radar_base','t':NS+'block/'+tex}); 
    ecrit(f'models/block/{nom}.json',dict(base,elements=E)); 
    ecrit(f'models/block/{nom}_damaged.json',dict(parent=NS+'block/'+nom,textures={'particle':NS+'block/radar_base_damaged','t':NS+f'block/{tex}_damaged'}))
    U=[{k:v for k,v in e.items() if k not in('light_emission','shade')} for e in E]; ecrit(f'models/block/{nom}_partial.json',dict(textures={'particle':NS+'block/radar_base_partial','t':NS+f'block/{tex}_partial'},elements=U)); ecrit(f'models/block/{nom}_off.json',dict(textures={'particle':NS+'block/radar_base','t':NS+f'block/{tex}_off'},elements=U))
quads={}
for x in range(2):
    for y in range(3):
        for z in range(2):
            L=[b for b in S if tuple(np.clip(np.floor(b.O+np.array((-1e-3,-1e-3,-1e-3))),0,(1,2,1)).astype(int))==(x,y,z)]
            if not L: continue
            E=elements(L,ps,'#t',-np.array((x,y,z),float),cases=True); quads[x,y,z]=(len(E),sum(len(e['faces']) for e in E)); etats(f'radar_{x}{y}{z}',E,'radar_base')
E=elements(T,pt,'#t',np.array((.5,.25,.5))); print('par case (elements, quads)',quads,'tete',len(E),sum(len(e['faces']) for e in E),'total elements',sum(a for a,_ in quads.values())+len(E)); etats('radar_head',E,'radar_head')
for b in T: b.O=b.O+TETE+np.array((1,0,1))
E=elements(S,ps,'#t',np.array((.5-.5,-.22,.5-.5))+.0,.5)+elements(T,pt,'#h',np.array((0,-.22,0))+.0,.5)
ecrit('models/item/radar.json',dict(parent='minecraft:block/block',textures={'particle':NS+'block/radar_base','t':NS+'block/radar_base','h':NS+'block/radar_head'},display=dict(gui=dict(rotation=[24,205,0],translation=[0,-.4,0],scale=[.70,.70,.70]),ground=dict(rotation=[0,0,0],translation=[0,3,0],scale=[.35,.35,.35]),fixed=dict(rotation=[0,180,0],translation=[0,0,0],scale=[.6,.6,.6]),thirdperson_righthand=dict(rotation=[70,45,0],translation=[0,2.5,0],scale=[.42,.42,.42]),firstperson_righthand=dict(rotation=[0,155,0],translation=[0,1.2,0],scale=[.26,.26,.26]),firstperson_lefthand=dict(rotation=[0,155,0],translation=[0,1.2,0],scale=[.26,.26,.26])),elements=E))
ecrit('items/radar.json',dict(model=dict(type='minecraft:model',model=NS+'item/radar')))
# --- blockstate : 24 orientations, 12 cases, 4 etats ---
O={'down_east':(90,90,0),'down_north':(90,0,0),'down_south':(90,180,0),'down_west':(90,270,0),'east_down':(180,270,0),'east_north':(90,0,270),'east_south':(270,0,90),'east_up':(0,90,0),'north_down':(0,0,180),'north_east':(0,0,90),'north_up':(0,0,0),'north_west':(0,0,270),'south_down':(180,0,0),'south_east':(0,180,90),'south_up':(0,180,0),'south_west':(0,180,270),'up_east':(270,270,0),'up_north':(270,180,0),'up_south':(270,0,0),'up_west':(270,90,0),'west_down':(180,90,0),'west_north':(90,0,90),'west_south':(270,0,270),'west_up':(0,270,0)}
D=dict(down=(0,-1,0),up=(0,1,0),north=(0,0,-1),south=(0,0,1),west=(-1,0,0),east=(1,0,0)); I={v:i for i,v in enumerate(D.values())}; V={}
def cage(o,x,y,z):
    f,u=(np.array(D[k]) for k in o.split('_')); e=np.cross(f,u); g=0
    for d,ext in (((0,-1,0),y==0),((0,1,0),y==2),((0,0,-1),z==0),((0,0,1),z==1),((-1,0,0),x==0),((1,0,0),x==1)):
        if ext: g|=1<<I[tuple(int(v) for v in e*d[0]+u*d[1]-f*d[2])]
    return g
assert cage('north_up',0,0,0)==1+4+16
for o,(rx,ry,rz) in O.items():
    r={k:v for k,v in (('x',rx),('y',ry),('z',rz)) if v}
    for z in range(2):
        for y in range(3):
            for x in range(2):
                p=x+2*(y+3*z); k=f'orientation={o},part={p}'; vide=(x,y,z) not in quads
                for s,suf in (('complete,lit=true',''),('complete,lit=false','_off'),('damaged','_damaged'),('partial','_partial')):
                    V[f'build_stage={s},{k}']=dict(model='spacecraft:block/multicell_empty') if vide else {'fabric:type':'spacecraft:multicell_part','model':NS+f'block/radar_{x}{y}{z}{suf}',**r}
                V[f'build_stage=frame,{k}']=dict(model=f'spacecraft:block/construction_frame_cage_{cage(o,x,y,z)}')
ecrit('blockstates/radar.json',dict(variants=V)); ecrit('blockstates/radar_head.json',dict(variants={'':dict(model=NS+'block/radar_head')}))
for s in ('damaged','partial','off'): ecrit(f'blockstates/radar_head_{s}.json',dict(variants={'':dict(model=NS+f'block/radar_head_{s}')}))
