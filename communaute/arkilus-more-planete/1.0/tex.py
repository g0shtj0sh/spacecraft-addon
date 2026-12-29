import numpy as np
from PIL import Image
rng=np.random.default_rng(7)
G=rng.random((64,64,64))
def vn(p):
    i=np.floor(p).astype(int);f=p-i;f=f*f*(3-2*f);r=0
    for dx in(0,1):
     for dy in(0,1):
      for dz in(0,1):
        w=(f[...,0] if dx else 1-f[...,0])*(f[...,1] if dy else 1-f[...,1])*(f[...,2] if dz else 1-f[...,2])
        r=r+w*G[(i[...,0]+dx)%64,(i[...,1]+dy)%64,(i[...,2]+dz)%64]
    return r
def fbm(p,o=6):
    s=0;a=.5
    for k in range(o):
        s=s+a*vn(p*2**k+k*17.3);a*=.5
    return s/(1-.5**o)
def ss(a,b,x):
    t=np.clip((x-a)/(b-a),0,1);return t*t*(3-2*t)
def mix(c,col,t): return c+(np.array(col)-c)*t[...,None]
# normal, u, v : même repère que EarthFace (ordre TOP, EAST, WEST, SOUTH, NORTH, BOTTOM)
F=[((0,1,0),(1,0,0),(0,0,1)),((1,0,0),(0,-1,0),(0,0,1)),((-1,0,0),(0,1,0),(0,0,1)),
   ((0,0,1),(1,0,0),(0,-1,0)),((0,0,-1),(1,0,0),(0,1,0)),((0,-1,0),(1,0,0),(0,0,-1))]
S=512
atlas=Image.new('RGB',(S*3,S*2))
for k,(n,u,v) in enumerate(F):
    t=(np.arange(S)+.5)/S*2-1
    a,b=np.meshgrid(t,t)
    p=np.array(n)+a[...,None]*np.array(u)+b[...,None]*np.array(v)
    w=np.stack([fbm(p*2+o,4) for o in(3,11,23)],-1)-.5
    q=p+w*.45
    c=np.zeros(p.shape)+np.array((160,101,60.))
    c=mix(c,(128,70,45),ss(.45,.68,fbm(q*1.6+5)))       # rouille
    c=mix(c,(197,145,82),ss(.48,.70,fbm(q*2.1+31)))     # ocre
    c=mix(c,(214,170,112),ss(.60,.76,fbm(q*1.3+47)))    # plaines claires
    c=mix(c,(92,82,62),ss(.60,.72,fbm(q*2.6+13)))       # taches sombres
    c*=(.62+.76*fbm(q*7+2,5))[...,None]
    s=p*np.array((1.3,4.2,1.3))+w*1.4                    # nuages étirés
    cl=ss(.50,.74,fbm(s+41))*ss(.46,.66,fbm(p*1.4+71))
    pole=ss(.62,.98,np.abs(p[...,1])/np.sqrt((p**2).sum(-1))*1.15+(fbm(q*4)-.5)*.5)
    cl=np.clip(cl*.95+pole*ss(.42,.7,fbm(q*5+9))*.7,0,1)
    c=mix(c,(222,220,216),cl)
    edge=np.sort(np.abs(p),axis=-1)[...,1]               # liseré atmosphérique sur les arêtes
    c=mix(c,(150,172,196),ss(.88,1.0,edge)*.45)
    c=c*.86+c.mean(-1,keepdims=True)*.14
    atlas.paste(Image.fromarray(np.clip(c,0,255).astype(np.uint8)),(k%3*S,k//3*S))
atlas.save('res/assets/arkilus/textures/environment/arkilus.png')
# aperçu : cube vu en biais, éclairé depuis la gauche
W=600;img=np.zeros((W,W,3))+6
yy,xx=np.mgrid[0:W,0:W];sx=(xx-W/2)/170;sy=(W/2-yy)/170
def norm(a):a=np.array(a,float);return a/np.linalg.norm(a)
d=-norm((.55,.45,1));r=norm(np.cross(d,(0,1,0)));up=np.cross(r,d)
o=sx[...,None]*r+sy[...,None]*up-d*6
best=np.full(xx.shape,1e9);A=np.array(atlas,float);L=norm((-.6,.4,.7))
for k,(n,u,v) in enumerate(F):
    n,u,v=map(np.array,(n,u,v));den=d@n
    if den>=0: continue
    tt=(1-o@n)/den;h=o+tt[...,None]*d;a=h@u;b=h@v
    m=(np.abs(a)<=1)&(np.abs(b)<=1)&(tt<best)
    px=(k%3*S+np.clip((a+1)/2*S,0,S-1)).astype(int);py=(k//3*S+np.clip((b+1)/2*S,0,S-1)).astype(int)
    nn=np.clip(h,-1,1)**5;nn/=np.linalg.norm(nn,axis=-1,keepdims=True)+1e-9
    li=.06+.94*ss(-.2,.6,nn@L)
    img[m]=(A[py,px]*li[...,None])[m];best[m]=tt[m]
Image.fromarray(img.astype(np.uint8)).save('preview.png')
