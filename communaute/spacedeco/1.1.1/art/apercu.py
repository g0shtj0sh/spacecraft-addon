"""Relit les fichiers de make_traps.py comme le fait le jeu et dessine une trappe entière : vignettes, icônes et vérifications."""
import struct,sys,math; import numpy as np
from PIL import Image, ImageDraw, ImageFont
sys.path.insert(0,'art'); import trappes as T
A='src/main/resources/assets/spacedeco/'; I=lambda f:np.asarray(Image.open(A+'textures/block/trap/'+f+'.png').convert('RGBA')).astype(float)
class Mesh:
    def __init__(s,style,n):
        b=open(A+f'trap/{style}_{n}.bin','rb').read(); s.p=0
        def rd(f): v=struct.unpack_from('>'+f,b,s.p); s.p+=struct.calcsize('>'+f); return v
        s.style=style; s.n,s.N,s.rond,*h=rd('BBB3BB3B'); s.lamp=h[4:]
        def lst(col):
            L=[]
            for _ in range(rd('H')[0]):
                f=rd('BBBBBbbB'); f=f[:7]+(f[7]&7,); f+=rd('Bbb') if col else rd('BB') if f[0]%8==6 else (); L.append(f)
            return L
        s.closed=[lst(False) for _ in range(s.n**2)]; s.open=[lst(False) for _ in range(s.n**2)]; s.pal=[rd('3B') for _ in range(rd('B')[0])]; s.im=[lst(True) for _ in range(s.N)]; assert s.p==len(b)
def quads(f,n,e=.22):
    """-> liste de (4 coins, sprite, 4 uv, matière, ombre) ; unités : 1/32 de bloc."""
    g,x,y,w,h,bas,haut,k=f[:8]; t=g>=8; g%=8; W=n*32; out=[]
    if g==7:
        c=[(x,haut,y),(x,haut,y+h),(x+w,haut,y+h),(x+w,haut,y)]; uv=[(.5,.5)]*4; return [(c,'shaft',uv,0,1.),(c[::-1],'shaft',uv,0,.5)]
    if g in(0,5):
        Y=haut+(bas*.03 if g==0 else .1); uv=[(x/W,y/W),(x/W,(y+h)/W),((x+w)/W,(y+h)/W),((x+w)/W,y/W)]; c=[(x,Y,y),(x,Y,y+h),(x+w,Y,y+h),(x+w,Y,y)]
        sp='ring' if g==5 else 'style'; out.append((c,sp,uv,k,1.)); out.append(([(a,32-b,d) for a,b,d in c][::-1],sp,uv[::-1],k,.5)); return out
    if g==6: ax,ay,bx,by=x,y,w,h; tex=[(f[8]+.5)/W,(f[9]+.5)/W]; uv=[tex]*4
    else:
        ax,ay,bx,by={1:(x+w,y,x,y),2:(x,y+1,x+w,y+1),3:(x,y,x,y+w),4:(x+1,y+w,x+1,y)}[g]
        u0,v0,u1,v1={1:(x+w,y,x,y+1),2:(x,y,x+w,y+1),3:(x,y,x+1,y+w),4:(x,y+w,x+1,y)}[g]
        uv=[(u0/W,v0/W),(u0/W,v1/W),(u1/W,v1/W),(u1/W,v0/W)] if g<3 else [(u0/W,v0/W),(u1/W,v0/W),(u1/W,v1/W),(u0/W,v1/W)]
    L=abs(bx-ax)+abs(by-ay); sh=.8 if abs(by-ay)<abs(bx-ax) else .6
    wall=lambda lo,hi:[(ax,hi,ay),(ax,lo,ay),(bx,lo,by),(bx,hi,by)]  # e : un rien plus haut que la dernière couche du dessus
    if t: l=min(1,L/32); out.append((wall(32-haut-e,haut+e),'shaft',[(0,0),(0,1),(l,1),(l,0)],0,sh))
    else: out.append((wall(bas,haut+e),'style',uv,k,sh)); out.append((wall(32-haut-e,32-bas),'style',uv,k,sh))
    return out
def draw(Q,tex,tint,W0,H0,z=3.55,yaw=-18,pitch=56,n=3,flip=False,fond=(60,64,72)):
    ya,pi=math.radians(yaw),math.radians(pitch); r=np.array((math.cos(ya),0,math.sin(ya))); f=np.array((math.sin(ya)*math.cos(pi),-math.sin(pi),-math.cos(ya)*math.cos(pi))); up=np.cross(r,f); up=up if up[1]>0 else -up
    if flip: f=f*np.array((1,-1,1)); up=up*np.array((1,-1,1))
    img=np.full((H0,W0,3),fond,float); zb=np.full((H0,W0),1e9); o=np.array((n*16,16,n*16)); cull=0
    vitres=[q for q in Q if q[3]==4]; pr=lambda q:-float((np.mean(np.array(q[0],float),0)-o)@f); vu=np.zeros((H0,W0),bool)
    for c,sp,uv,k,sh in [q for q in Q if q[3]!=4]+sorted(vitres,key=pr):
        P=(np.array(c,float)-o)/2; nrm=np.cross(P[1]-P[0],P[2]-P[1])
        if nrm@f>=-1e-9: cull+=1; continue   # face arrière : jamais dessinée
        sx=P@r*z+W0/2; sy=-(P@up)*z+H0/2; d=P@f; x0,x1,y0,y1=int(max(0,sx.min())),int(min(W0,sx.max()+2)),int(max(0,sy.min())),int(min(H0,sy.max()+2))
        if x0>=x1 or y0>=y1: continue
        X,Y=np.meshgrid(np.arange(x0,x1)+.5,np.arange(y0,y1)+.5); M=np.array([[sx[1]-sx[0],sx[3]-sx[0]],[sy[1]-sy[0],sy[3]-sy[0]]]); det=np.linalg.det(M)
        if abs(det)<1e-9: continue
        a=((X-sx[0])*M[1,1]-(Y-sy[0])*M[0,1])/det; b=((Y-sy[0])*M[0,0]-(X-sx[0])*M[1,0])/det; e=1e-6; ok=(a>=-e)&(a<1+e)&(b>=-e)&(b<1+e); D=d[0]+a*(d[1]-d[0])+b*(d[3]-d[0])
        if isinstance(sp,tuple): col=np.tile(np.array(sp+(255,),float),(ok.shape+(1,)))
        else:
            t=tex[sp]; u=uv[0][0]+a*(uv[1][0]-uv[0][0])+b*(uv[3][0]-uv[0][0]); v=uv[0][1]+a*(uv[1][1]-uv[0][1])+b*(uv[3][1]-uv[0][1]); H,Wt=t.shape[:2]; col=t[np.clip((v*H).astype(int),0,H-1),np.clip((u*Wt).astype(int),0,Wt-1)]
        if k==4:   # une vitre laisse voir ce qu'il y a derrière ; un peu plus marquée que dans le jeu, l'image est petite
            al=np.full(ok.shape,150 if sp[1]>235 else 92 if sp[1]>195 else 58) if isinstance(sp,tuple) else col[...,3]; al=np.minimum(1,al/255+.18)[...,None]; ok&=D<zb[y0:y1,x0:x1]; b=img[y0:y1,x0:x1]; b[ok]=(b*(1-al)+col[...,:3]*al)[ok]; vu[y0:y1,x0:x1]|=ok; continue
        ok&=(col[...,3]>127)&(D<zb[y0:y1,x0:x1]); img[y0:y1,x0:x1][ok]=(col[...,:3]*tint[k]/255*sh)[ok]; zb[y0:y1,x0:x1][ok]=D[ok]
    return Image.fromarray(np.dstack([np.clip(img,0,255),np.where((zb<1e8)|vu,255,0)]).astype(np.uint8))
def scene(style,n,i,paint=None,W0=300,H0=200,**kw):
    m=Mesh(style,n); tex=dict(style=I(f'{style}_{n}'),ring=I(f'ring_{n}'),shaft=I('shaft'),side=I('side')); tint=T.teintes(style,m.lamp if i==0 else (255,196,88),paint); Q=[]
    for L in (m.closed if i==0 else m.open):
        for f in L: Q+=quads(f,n)
    w=n*32
    for k in range(n):
        for (ax,az,bx,bz),sh in (((k*32+32,0,k*32,0),.8),((k*32,w,k*32+32,w),.8),((0,k*32,0,k*32+32),.6),((w,k*32+32,w,k*32),.6)): Q.append(([(ax,32,az),(ax,0,az),(bx,0,bz),(bx,32,bz)],'side',[(0,0),(0,1),(1,1),(1,0)],1,sh))
    if i and i<m.N:
        for f in m.im[i]:
            for c,sp,uv,k,sh in quads(f[:8],n): Q.append((c,sp if sp=='shaft' else m.pal[f[8]],uv,k,sh))
    return draw(Q,tex,tint,W0,H0,n=n,**kw)
