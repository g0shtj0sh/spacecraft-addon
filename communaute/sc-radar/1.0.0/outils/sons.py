"""Les quatre sons du radar, fabriques ici : aucun fichier pris ailleurs."""
import numpy as np, soundfile as sf, os
from scipy.signal import butter, sosfilt
O='../src/main/resources/assets/spaceradar/sounds/radar/'; os.makedirs(O,exist_ok=True); R=44100; rng=np.random.default_rng(7)
def t(s): return np.arange(int(s*R))/R
def filtre(x,lo,hi): return sosfilt(butter(2,[lo,hi],'band',fs=R,output='sos'),x)
def boucle(n,lo,hi):
    f=np.fft.rfftfreq(n,1/R); m=np.exp(-((np.log(np.maximum(f,1))-np.log(np.sqrt(lo*hi)))/(np.log(hi/lo)/2))**2); x=np.fft.irfft(m*np.exp(2j*np.pi*rng.random(len(f))),n); return x/np.abs(x).max()
def ecrit(nom,x,pic):
    x=x/np.abs(x).max()*pic; sf.write(O+nom+'.ogg',x.astype(np.float32),R,format='OGG',subtype='VORBIS'); print(nom,round(len(x)/R,2),'s  saut',round(float(abs(x[0]-x[-1])),4),' rms',round(float(np.sqrt((x**2).mean())),3))
# Un tour = 3 s : toutes les frequences font un nombre entier de periodes, la boucle ne claque pas.
T=3.0; u=t(T); q=lambda f:round(f*T)/T; s=lambda f,p=0:np.sin(2*np.pi*q(f)*u+p); lent=2*np.pi*u/T
x=.50*s(58)+.30*s(116,1)+.14*s(174,.4)+.07*s(290,2)
x*=1+.10*np.sin(lent)+.05*np.sin(8*lent)
x+=.055*s(696)*(1+.5*np.sin(24*lent))+.03*s(1044,1)*(1+.6*np.sin(12*lent+1))
x+=.16*boucle(len(u),180,900)*(1+.55*np.sin(lent-1))
ecrit('turn',x,.72)
u=t(1.7); k=np.clip(u/1.5,0,1); f=26+(58-26)*k**1.4; p=2*np.pi*np.cumsum(f)/R
x=(.5*np.sin(p)+.3*np.sin(2*p)+.14*np.sin(3*p)+.05*np.sin(12*p))*k**.7*np.clip((1.7-u)/.35,0,1)
x+=.55*np.exp(-u*42)*filtre(rng.normal(size=len(u)),240,1900)+.35*np.exp(-u*26)*np.sin(2*np.pi*92*u)
for a,h in ((1.12,880),(1.26,1320)): v=np.clip(u-a,0,None); x+=.16*(u>a)*np.exp(-v*16)*np.sin(2*np.pi*h*v)
ecrit('start',x,.8)
u=t(2.2); k=np.clip(1-u/2,0,1); f=22+(58-22)*k**1.3; p=2*np.pi*np.cumsum(f)/R
x=(.5*np.sin(p)+.3*np.sin(2*p)+.14*np.sin(3*p)+.05*np.sin(12*p))*k**.8*np.clip(u/.03,0,1)
v=np.clip(u-1.86,0,None); x+=(u>1.86)*(.4*np.exp(-v*46)*filtre(rng.normal(size=len(u)),180,1300)+.35*np.exp(-v*24)*np.sin(2*np.pi*78*v))
ecrit('stop',x,.75)
u=t(1.5); x=np.zeros(len(u))
for a,g in ((0,1),(.27,.34),(.54,.13)): v=np.clip(u-a,0,None); x+=g*(u>=a)*np.clip(v/.004,0,1)*np.exp(-v*6.5)*(np.sin(2*np.pi*1180*v)+.35*np.exp(-v*5)*np.sin(2*np.pi*2360*v)+.12*np.exp(-v*14)*np.sin(2*np.pi*3150*v))
ecrit('echo',x*np.clip((1.5-u)/.2,0,1),.7)
