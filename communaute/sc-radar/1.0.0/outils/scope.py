"""Le fond du rond et son rayon qui balaye, dessines au double de leur taille a l'ecran : l'ecran du radar, puis le petit du cockpit."""
import numpy as np; from PIL import Image; import os
O='../src/main/resources/assets/spaceradar/textures/gui/'; os.makedirs(O,exist_ok=True); K=4
def rond(taille,R,suf,epais,petit):
    N=taille*2; n=taille
    y,x=np.mgrid[0:n*K,0:n*K]; X=(x+.5)/K-n/2; Y=(y+.5)/K-n/2; r=np.hypot(X,Y); a=np.arctan2(X,-Y); e=epais/2
    h=lambda s:np.array([int(s[i:i+2],16) for i in (0,2,4)],float)
    im=np.zeros((n*K,n*K,3))+h('0a1216'); d=r<R+3 if not petit else r<R+2; g=np.clip(1-r/(R+3),0,1)[...,None]; im[d]=(h('0a1f27')*(1-g)+h('10404d')*g)[d]
    def trait(m,c,f): im[m]=im[m]*(1-f)+h(c)*f
    for q,f in (((R/2,.6),(R,1.)) if petit else ((R/4,.35),(R/2,.6),(R*3/4,.35),(R,1.))): trait(abs(r-q)<e,'2f8ea0',f)
    trait((abs(X)<e)&(r<R)|(abs(Y)<e)&(r<R),'2f8ea0',.45)
    for k in range(0,72,6 if petit else 1):
        b=k*np.pi/36; u=X*np.sin(b)-Y*np.cos(b); v=X*np.cos(b)+Y*np.sin(b); L=(5 if k%18==0 else 3 if k%6==0 else 1.4)*(.7 if petit else 1); trait((abs(v)<e*.8)&(u>R-L)&(u<R),'55cfe2',.9 if k%6==0 else .5)
    t=n/2-1; trait((abs(X)<(Y+t)*.8)&(Y>-t)&(Y<-t+(3 if petit else 4.5)),'ffb000',1)
    trait(((y//K)%4<1)&d,'000000',.10)
    f=lambda m,p:Image.fromarray(np.clip(m,0,255).astype(np.uint8)).resize((N,N),Image.BOX).save(O+p+suf+'.png')
    f(im,'scope')
    b=(-a/(2*np.pi))%1; al=np.where(r<R,np.clip(1-b/.30,0,1)**1.8*120,0); al=np.where((r<R)&((r*np.minimum(b,1-b)*2*np.pi)<e*1.2)&(Y<0),235,al); c=np.zeros((n*K,n*K,4)); c[...,:3]=h('5ff0dc'); c[...,3]=al; f(c,'beam')
# fond, traits fins, cercle, graduations, rayon, bord du rayon, fleche du haut
BLEU_VERT=('07161c','7fe0f0','86ebfb','b4f4ff','5ff0dc','8ffff0','ffb000')
def leger(G,O=O,n=88,R=40,fond=.30,trait=.88,pal=BLEU_VERT,p=''):
    """Le rond du cockpit : un voile sombre leger, des traits fins bordes de sombre pour rester lisibles sur un ciel clair. G : la taille d'interface de Minecraft."""
    S=4; y,x=np.mgrid[0:n*G*S,0:n*G*S]; X=(x+.5)/(G*S)-n/2; Y=(y+.5)/(G*S)-n/2; r=np.hypot(X,Y); a=np.arctan2(X,-Y); h=lambda s:np.array([int(s[i:i+2],16) for i in (0,2,4)],float)
    c=np.zeros(r.shape+(3,))+h(pal[0]); al=np.where(r<R+.3,fond,0.)
    def t(m,col,f): c[m]=(c[m]*al[m][:,None]*(1-f)+h(col)*f)/np.maximum(al[m]*(1-f)+f,1e-6)[:,None]; al[m]=al[m]*(1-f)+f
    t(abs(r-R)<1.35,'061015',.42); t(abs(r-R/2)<.9,'061015',.16); t(((abs(X)<.8)|(abs(Y)<.8))&(r<R),'061015',.12)
    t(abs(r-R/2)<.35,pal[1],.55*trait); t(abs(r-R)<.5,pal[2],trait); t(((abs(X)<.3)|(abs(Y)<.3))&(r<R),pal[1],.40*trait)
    for k in range(12):
        b=k*np.pi/6; u=X*np.sin(b)-Y*np.cos(b); v=X*np.cos(b)+Y*np.sin(b); t((abs(v)<.4)&(u>R-(3.4 if k%3==0 else 2))&(u<R),pal[3],trait)
    T=n/2-1; t((abs(X)<(Y+T+.9)*.8)&(Y>-T-.9)&(Y<-T+3.8),'061015',.6); t((abs(X)<(Y+T)*.8)&(Y>-T)&(Y<-T+3),pal[6],1.)
    f2=lambda m:m.reshape(n*G,S,n*G,S,-1).mean((1,3))
    def f(c,al,nom): A=f2(al)[...,0]; C=f2(c*al[...,None])/np.maximum(A,1e-6)[...,None]; Image.fromarray(np.clip(np.dstack([C,A*255]),0,255).astype(np.uint8),'RGBA').save(O+f'{nom}_cockpit_{G}{p}.png')
    f(c,al,'scope'); b=(-a/(2*np.pi))%1; d=r*np.minimum(b,1-b)*2*np.pi; c=np.zeros_like(c)+h(pal[4]); e=np.where(r<R,np.clip(1-b/.30,0,1)**1.8*.42,0)
    m=(r<R)&(d<1.)&(Y<0); c[m]=h('061015'); e[m]=.35; m=(r<R)&(d<.45)&(Y<0); c[m]=h(pal[5]); e[m]=.9; f(c,e,'beam')
if __name__=='__main__':
    rond(146,66,'',1.,False)
    for G in (2,3,4): leger(G)
