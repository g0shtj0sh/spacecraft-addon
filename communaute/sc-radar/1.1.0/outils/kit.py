"""Boite a outils : formes, textures peintes face par face, apercu 3D. Une face = un plan (A,U,V en blocs) et un polygone (u,v) avec sa texture."""
import numpy as np, math, zlib
from PIL import Image, ImageFilter
def rot(x=0,y=0,z=0):
    x,y,z=(math.radians(a) for a in (x,y,z)); cx,sx,cy,sy,cz,sz=math.cos(x),math.sin(x),math.cos(y),math.sin(y),math.cos(z),math.sin(z)
    return np.array([[cz,-sz,0],[sz,cz,0],[0,0,1]])@np.array([[cy,0,sy],[0,1,0],[-sy,0,cy]])@np.array([[1,0,0],[0,cx,-sx],[0,sx,cx]])
def rgb(h): return np.array([int(h[i:i+2],16) for i in (0,2,4)],float)/255
# --- matieres : (couleur 64x64x3, lueur 64x64) ---
def bruit(g,n,p):
    k=64//p; a=g.random((k,k)); return np.kron(a,np.ones((p,p)))
def tole(c,graine=1,cote=32,rivets=True,usure=.0,force=1):
    g=np.random.default_rng(graine); t=.5*bruit(g,64,1)+.3*bruit(g,64,2)+.2*bruit(g,64,8); t=(np.floor(t*5)/5-.4)*.13*force
    im=rgb(c)[None,None]*(1+t[...,None]); y,x=np.mgrid[0:64,0:64]
    for a in (x%cote,y%cote): im[a==0]*=.66; im[a==1]*=1.10
    if rivets:
        for d in (4,cote-4): 
            for e in (4,cote-4): im[(x%cote==d)&(y%cote==e)]*=.55; im[(x%cote==d)&(y%cote==e-1)]*=1.22
    if usure:
        m=(bruit(g,64,2)+bruit(g,64,4))/2>1-usure; im[m]=im[m]*.72+.02
    return np.clip(im,0,1),np.zeros((64,64))
def grille(c,f='0b0d11'):
    y,x=np.mgrid[0:64,0:64]; im=np.broadcast_to(rgb(f),(64,64,3)).copy(); im[y%4<2]=rgb(c); im[y%4==0]*=1.25; im[x%16<1]=rgb(c)*.7; return np.clip(im,0,1),np.zeros((64,64))
def danger(a='e8a020',b='15161a'):
    y,x=np.mgrid[0:64,0:64]; im=np.where((((x+y)//5)%2==0)[...,None],rgb(a),rgb(b)); return im*(.94+.06*((x*7+y*13)%5/4))[...,None],np.zeros((64,64))
def lueur(c,c2='ffffff',graine=5):
    g=np.random.default_rng(graine); t=np.clip(.55*bruit(g,64,4)+.45*bruit(g,64,2),0,1)[...,None]; return rgb(c)*(1-t*.55)+rgb(c2)*t*.55,np.ones((64,64))
def ecaille(c,c2,veine=None,graine=3,n=26):
    g=np.random.default_rng(graine); p=g.random((n,2))*64; y,x=np.mgrid[0:64,0:64]; d=[]
    for a,b in p:
        dx=np.abs(x-a); dy=np.abs(y-b); d.append(np.hypot(np.minimum(dx,64-dx),np.minimum(dy,64-dy)))
    d=np.sort(np.array(d),0); e=d[1]-d[0]; t=np.clip(d[0]/9,0,1); t=np.floor(t*5)/5; im=rgb(c)*(1-t[...,None])+rgb(c2)*t[...,None]; im*=(.95+.1*bruit(g,64,1))[...,None]; l=np.zeros((64,64)); m=e<1.1
    im[m]*=.45
    if veine: v=m&(bruit(g,64,8)>.45); im[v]=rgb(veine); l[v]=1
    return np.clip(im,0,1),l
def pierre(c,trait=None,graine=7):
    g=np.random.default_rng(graine); t=.4*bruit(g,64,1)+.3*bruit(g,64,4)+.3*bruit(g,64,16); im=rgb(c)[None,None]*(1+(np.floor(t*6)/6-.45)[...,None]*.55); l=np.zeros((64,64))
    if trait:
        m=np.zeros((64,64),bool)
        for k in range(4):
            x,y=(int(v)*4+2 for v in g.integers(1,15,2))
            for s in range(7):
                n=int(g.integers(1,5))*4; h=g.random()<.5; e=1 if g.random()<.5 else -1
                for j in range(n+1): m[(y+(0 if h else j*e))%64,(x+(j*e if h else 0))%64]=True
                if h: x+=n*e
                else: y+=n*e
        im[m]=rgb(trait); l[m]=1
    return np.clip(im,0,1),l
FN={'n':((1,1,0),(-1,0,0),(0,-1,0)),'s':((0,1,1),(1,0,0),(0,-1,0)),'w':((0,1,0),(0,0,1),(0,-1,0)),'e':((1,1,1),(0,0,-1),(0,-1,0)),'u':((0,1,0),(1,0,0),(0,0,1)),'d':((0,0,1),(1,0,0),(0,0,-1))}
class Modele:
    def __init__(s,mats,ppb=16): s.m=mats; s.f=[]; s.R=np.eye(3); s.T=np.zeros(3); s.ppb=ppb; s.k=0; s.os='corps'; s.nb=0; s.bx=[]
    def dans(s,pos=(0,0,0),r=(0,0,0),os=None):
        m=s
        class C:
            def __enter__(c): c.e=(m.R,m.T,m.os); m.T=m.T+m.R@np.array(pos,float); m.R=m.R@rot(*r); m.os=os or m.os
            def __exit__(c,*a): m.R,m.T,m.os=c.e
        return C()
    def boite(s,c,t,mat,r=(0,0,0),pointe=None,faces=None,deco=(),lum=1.,sans=''):
        """c centre, t taille ; pointe=(axe signe, fx, fy[, dx, dy]) : retrecit ce bout ; faces : matiere par cote"""
        s.nb+=1; c=np.array(c,float); t=np.array(t,float); P={}
        for i in (0,1):
            for j in (0,1):
                for k in (0,1):
                    q=(np.array((i,j,k))-.5)*t
                    if pointe:
                        for ax,*f in ([pointe] if isinstance(pointe[0],str) else pointe):
                            a='xyz'.index(ax[1]); 
                            if ((i,j,k)[a]==1)==(ax[0]=='+'):
                                o=[b for b in range(3) if b!=a]; q[o[0]]=q[o[0]]*f[0]+(f[2] if len(f)>2 else 0); q[o[1]]=q[o[1]]*f[1]+(f[3] if len(f)>3 else 0)
                    P[i,j,k]=q
        R=s.R@rot(*r); O=s.T+s.R@c; s.bx.append((O,R,t,s.os))
        for n,(a,u,v) in FN.items():
            if n in sans: continue
            a,u,v=(np.array(z) for z in (a,u,v)); C=[P[tuple(z)] for z in (a,a+u,a+u+v,a+v)]
            nr=np.cross(C[2]-C[0],C[3]-C[1]); L=np.linalg.norm(nr)
            if L<1e-9: continue
            nr/=L; U=C[1]-C[0]+C[2]-C[3]; U=U-nr*(U@nr); 
            if np.linalg.norm(U)<1e-9: U=u.astype(float)
            U/=np.linalg.norm(U); V=np.cross(U,nr); 
            if V@(C[3]-C[0]+C[2]-C[1])<0: V=-V
            b=C[0]; p=np.array([((z-b)@U,(z-b)@V) for z in C]); m0=p.min(0); p-=m0; b=b+U*m0[0]+V*m0[1]; w,h=p.max(0)
            if w<1e-6 or h<1e-6: continue
            mt=(faces or {}).get(n,mat); s._peint(O+R@b,R@U,R@V,p,w,h,mt,[d for d in deco if d[0]==n],lum); s.f[-1].update(n=n,b=len(s.bx)-1)
    def _peint(s,A,U,V,p,w,h,mt,deco,lum):
        d=s.ppb; W,H=max(1,math.ceil(w*d-1e-6)),max(1,math.ceil(h*d-1e-6)); im,l=s.m[mt]; s.k+=1; g=zlib.crc32(f'{s.k}'.encode()); ox,oy=(g%8)*8,(g//8%8)*8
        if mt.startswith('='): ox=oy=0
        y,x=np.mgrid[0:H,0:W]; c=im[(y+oy)%64,(x+ox)%64].copy(); e=l[(y+oy)%64,(x+ox)%64].copy(); X=(x+.5)/d; Y=(y+.5)/d
        for dd in deco:
            _,kind,u0,v0,u1,v1,*a=dd; q=(X>=u0*w)&(X<u1*w)&(Y>=v0*h)&(Y<v1*h)
            if not q.any(): continue
            k,z=s.m[kind]; ys,xs=np.nonzero(q); c[q]=k[(ys-ys.min())%64,(xs-xs.min())%64]; e[q]=z[(ys-ys.min())%64,(xs-xs.min())%64]
            b=(q)&((ys.min()==y)|(xs.min()==x)|(ys.max()==y)|(xs.max()==x))
            if a and a[0]=='cadre': c[b]*=.35; e[b]=0
        if W>3 and H>3:
            for i in range(4):
                a,b=p[i],p[(i+1)%4]; L=np.linalg.norm(b-a)
                if L<1e-6: continue
                n=np.array((-(b-a)[1],(b-a)[0]))/L; dist=((X-a[0])*n[0]+(Y-a[1])*n[1])*d
                if ((p.mean(0)-a)@n)<0: dist=-dist
                k=1.20 if i in (0,3) else .66; z=(dist<1.02)&(e<.5); c[z]*=k; z=(dist>=1.02)&(dist<2.02)&(e<.5); c[z]*=1+(k-1)*.3
        s.f.append(dict(A=A,U=U,V=V,p=p,c=np.clip(c,0,1),e=e,os=s.os,lum=lum))
def tourne(faces,R,T): return [dict(f,A=R@f['A']+T,U=R@f['U'],V=R@f['V']) for f in faces]
SOL=np.array((-.45,.72,-.53)); SOL=SOL/np.linalg.norm(SOL)
def fond(W,H,graine=2,a='070a14',b='141a30',neb='3a2a5c'):
    g=np.random.default_rng(graine); y,x=np.mgrid[0:H,0:W]/H; im=rgb(a)*(1-y[...,None])+rgb(b)*y[...,None]; z=np.zeros((H,W))
    for k in range(7): cx,cy,r=g.random()*W/H,g.random(),.12+.3*g.random(); z+=np.exp(-((x-cx)**2+(y-cy)**2)/r**2)*g.random()
    im=im+rgb(neb)*(z*.32)[...,None]
    for k in range(420): i,j=g.integers(0,H-3),g.integers(0,W-3); q=int(g.integers(1,4)); im[i:i+q,j:j+q]+=g.random()**2*.9
    return np.clip(im,0,1).astype(np.float32)
def rendre(F,oeil,vise,champ=36,taille=(1200,800),ss=2,ciel=None,bloom=1.,amb=.50,contre='6a86c8'):
    W,H=taille[0]*ss,taille[1]*ss; C=np.array(oeil,float); D=np.array(vise,float)-C; D/=np.linalg.norm(D); Rg=np.cross(D,(0,1,0)); Rg/=np.linalg.norm(Rg); Up=np.cross(Rg,D); k=math.tan(math.radians(champ)/2)/(H/2)
    img=(fond(W,H) if ciel is None else np.broadcast_to(np.array(ciel,np.float32),(H,W,3))).copy(); Z=np.zeros((H,W),np.float32); L=np.zeros((H,W,3),np.float32)
    for f in F:
        A,U,V,p=f['A'],f['U'],f['V'],f['p']; n=np.cross(V,U)
        if n@(A-C)>0: n=-n
        Q=A+np.outer(p[:,0],U)+np.outer(p[:,1],V)-C; z=Q@D
        if z.min()<.05: continue
        sx=W/2+(Q@Rg)/z/k; sy=H/2-(Q@Up)/z/k; x0,x1=max(0,int(sx.min())),min(W,int(sx.max())+2); y0,y1=max(0,int(sy.min())),min(H,int(sy.max())+2)
        if x0>=x1 or y0>=y1: continue
        M=np.stack([U,V,A-C],1)
        if abs(np.linalg.det(M))<1e-9: continue
        I=np.linalg.inv(M); X=(np.arange(x0,x1)+.5-W/2)*k; Y=(H/2-np.arange(y0,y1)-.5)*k; a0,aR,aU=I@D,I@Rg,I@Up; q=[a0[i]+aR[i]*X[None]+aU[i]*Y[:,None] for i in range(3)]
        with np.errstate(all='ignore'): u,v=q[0]/q[2],q[1]/q[2]
        ok=(q[2]>Z[y0:y1,x0:x1]*(1+1e-6)); m=p.mean(0)
        for i in range(4):
            a,b=p[i],p[(i+1)%4]; e=b-a
            if e@e<1e-12: continue
            s=e[0]*(v-a[1])-e[1]*(u-a[0]); t=e[0]*(m[1]-a[1])-e[1]*(m[0]-a[0]); ok&=(s*np.sign(t)>=-1e-9)
        if not ok.any(): continue
        T=f['c']; h,w=T.shape[:2]; pu,pv=p.max(0); i=np.clip((v[ok]/pv*h).astype(int),0,h-1); j=np.clip((u[ok]/pu*w).astype(int),0,w-1); c=T[i,j]; e=f['e'][i,j][:,None]
        lum=amb+.62*max(0,n@SOL)+.08*n[1]; lum=max(lum,.24); bord=.20*max(0,-(n@SOL))*max(0,1-abs(n@D)); cc=np.where(e>.5,c*f['lum'],c*lum+rgb(contre)*bord)
        yy,xx=np.nonzero(ok); img[yy+y0,xx+x0]=np.clip(cc,0,1); Z[yy+y0,xx+x0]=q[2][ok]; L[yy+y0,xx+x0]=c*e
    im=Image.fromarray((np.clip(img,0,1)*255).astype(np.uint8)).resize(taille,Image.LANCZOS)
    if bloom:
        g=Image.fromarray((np.clip(L,0,1)*255).astype(np.uint8)).resize(taille,Image.BOX); o=np.asarray(im).astype(float)
        for r,a in ((5,.55),(16,.55),(44,.45)): o=255-(255-o)*(1-np.asarray(g.filter(ImageFilter.GaussianBlur(r))).astype(float)/255*a*bloom)
        im=Image.fromarray(np.clip(o,0,255).astype(np.uint8))
    return im
def joueur(pos,ang=0,ppb=16):
    """petit repere d'echelle : une combinaison, 1,8 bloc"""
    m=Modele(dict(b=tole('d9dbd6',4,16,False),n=tole('33363d',5,16,False),v=lueur('ffb030','ffe0a0')),ppb)
    with m.dans(pos,(0,ang,0)):
        for x in (-.125,.125): m.boite((x,.375,0),(.23,.75,.25),'b',faces=dict(d='n')); 
        m.boite((0,1.1,0),(.5,.72,.27),'b'); m.boite((0,1.12,.24),(.42,.6,.22),'n')
        for x in (-.37,.37): m.boite((x,1.08,-.05),(.22,.72,.25),'b',r=(18,0,0))
        m.boite((0,1.7,0),(.5,.5,.5),'b',deco=[('n','v',.12,.2,.88,.72,'cadre')])
    return m.f
