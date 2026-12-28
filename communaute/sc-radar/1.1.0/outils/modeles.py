from kit import *
from math import sin,cos,pi,hypot,atan2
def commun(): return dict(a=tole('dfe0da',1,16,True),b=tole('3b3e46',2,16),n=tole('1a1b20',4,16,False),g=grille('6a6f78'),h=danger(),o=tole('e08a1e',6,16,False),k=tole('9298a2',7,16),e=lueur('28e0ff','d8ffff'),v=lueur('40ff90','e0ffe8'),r=lueur('ff4a20','ffd090'),c=tole('b86a34',9,16,False))
def pupitre(m,z,y,w):                                       # petit ecran radar incline ; l'image est dans la texture
    with m.dans((0,y,z),(22.5,0,0)): m.boite((0,0,0),(w,.625,.1875),'b',deco=[('n','=scr',.06,.08,.94,.92)])
def ecran():
    y,x=np.mgrid[0:64,0:64]; im=np.zeros((64,64,3))+rgb('07222e'); l=np.ones((64,64))*.6; cx,cy=13,8; r=np.hypot(x-cx,y-cy)
    for q in (3.2,6.6): im[abs(r-q)<.55]=rgb('1f8fa6')
    im[(x==cx)|(y==cy)]=rgb('14566a'); a=np.arctan2(y-cy,x-cx); im[(r<6.8)&(a<-.5)&(a>-1.25)]=rgb('1c9e8c'); im[(abs(a+1.25)<.09)&(r<7)]=rgb('7dffd8')
    for i,j in ((17,4),(8,11)): im[(abs(x-i)<1)&(abs(y-j)<1)]=rgb('ff6a3a'); l[(abs(x-i)<1)&(abs(y-j)<1)]=1
    for k in range(4): im[(y==3+k*3)&(x>20)&(x<24)]=rgb('38c8e0')
    im[(y==3)&(x>1)&(x<5)]=rgb('ffb040'); l[im.sum(-1)>1.2]=1
    return im,l
def radar(t=0.):
    M=commun(); M['=scr']=ecran(); m=Modele(M,32)
    with m.dans(os='socle'):
        m.boite((0,.1875,0),(2,.375,2),'b',deco=[(f,'h',0,.5,1,1) for f in 'nsew']); m.boite((0,.6875,.0625),(1.75,.625,1.625),'a',deco=[('e','g',.2,.25,.8,.8,'cadre'),('w','g',.2,.25,.8,.8,'cadre'),('s','n',.25,.2,.75,.85,'cadre')]); m.boite((0,1.0625,.125),(1.375,.125,1.25),'k')
        for x in (-1,1):
            for z in (-1,1): m.boite((x*.875,.5625,z*.875),(.25,.375,.25),'o' if z<0 else 'k')
            m.boite((x*.9375,.6875,0),(.125,.25,.75),'k')
        pupitre(m,-.8125,.75,1.0625); m.boite((.6875,.8125,-.78),(.125,.125,.0625),'v'); m.boite((-.6875,.8125,-.78),(.125,.125,.0625),'r')
        for a,h in ((0,.25),(45,.1875)): m.boite((0,1.125+h/2,.125),(.875,h,.875),'b',r=(0,a,0)); m.boite((0,1.22,.125),(.9375,.0625 if a else .046875,.9375),'e',r=(0,a,0))
    with m.dans((0,1.375,.125),(0,40*t+24,0),os='tete'):
        m.boite((0,.09,.06),(.9375,.1875,.8125),'k'); m.boite((0,.5,.3),(.3125,.75,.25),'n')
        for x in (-1,1): m.boite((x*.375,.5625,.3),(.125,.875,.25),'a'); m.boite((x*.46875,.875,.3),(.0625,.1875,.1875),'o')
        with m.dans((0,1.0,.0),(-8,0,0),os='antenne'):
            P=[(1.95*sin(b*pi/180)*.765,1.95*(1-cos(b*pi/180))) for b in [(i-.5)*14 for i in range(-3,5)]]   # les aretes entre les plaques
            for i in range(-3,4):                           # reflecteur courbe, sept plaques qui se touchent
                (x0,z0),(x1,z1)=P[i+3],P[i+4]; w=hypot(x1-x0,z1-z0); h=1.0-.09*abs(i)
                with m.dans(((x0+x1)/2,0,.12-(z0+z1)/2),(0,atan2(z1-z0,x1-x0)*180/pi,0)):
                    m.boite((0,0,0),(w+.03,h,.0625),'a'); m.boite((0,0,.07),(.09,h-.05,.09),'k')
                    if abs(i)<3:
                        for y in (-1,1): m.boite((0,y*h*.5,-.015),(w+.06,.07,.125),'o')
            for i in (-1,1): m.boite((i*.20,-.05,-.42),(.0625,.0625,.95),'k',r=(0,i*16,0))
            m.boite((0,-.05,-.92),(.3125,.25,.1875),'n'); m.boite((0,-.05,-.80),(.1875,.125,.0625),'e'); m.boite((0,-.05,.36),(.625,.4375,.3125),'b',deco=[('s','g',.15,.2,.85,.8,'cadre')]); m.boite((0,.25,.36),(.125,.1875,.125),'r')
    return m
