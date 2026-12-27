"""Cherche dans les modèles exportés les faces posées exactement au même endroit et tournées du même côté : elles clignotent en jeu."""
import json, itertools, os, sys, numpy as np
M=os.path.dirname(os.path.abspath(__file__))+'/../src/main/resources/assets/spaceradar/models/block/'
AX=dict(down=(1,-1),up=(1,1),north=(2,-1),south=(2,1),west=(0,-1),east=(0,1))
def tourne(e,P):
    r=e.get('rotation')
    if not r: return P
    o=np.array(r['origin'],float); P=P-o
    L=[(r['axis'],r['angle'])] if 'axis' in r else [(a,r.get(a,0)) for a in 'xyz']
    for a,g in L:
        g=np.radians(g); c,s=np.cos(g),np.sin(g); R=dict(x=[[1,0,0],[0,c,-s],[0,s,c]],y=[[c,0,s],[0,1,0],[-s,0,c]],z=[[c,-s,0],[s,c,0],[0,0,1]])[a]; P=P@np.array(R).T
    return P+o
def faces(nom,dec):
    for n,e in enumerate(json.load(open(M+nom+'.json'))['elements']):
        a,b=np.array(e['from'],float),np.array(e['to'],float)
        for f in e['faces']:
            i,s=AX[f]; j,k=[q for q in range(3) if q!=i]; v=b[i] if s>0 else a[i]; P=np.zeros((4,3)); P[:,i]=v; P[:,j]=(a[j],b[j],b[j],a[j]); P[:,k]=(a[k],a[k],b[k],b[k])
            N=np.zeros((2,3)); N[1,i]=s; Q=tourne(e,np.vstack([P,N+P[0]])); yield (nom,n,f),Q[:4]+dec,Q[5]-Q[4]
def aire(P,Q,n):
    """L'aire commune de deux quads du même plan."""
    u=P[1]-P[0]; u/=np.linalg.norm(u); v=np.cross(n,u); A=np.c_[P@u,P@v]; B=np.c_[Q@u,Q@v]
    def sens(X): return X if sum(X[i][0]*X[(i+1)%4][1]-X[(i+1)%4][0]*X[i][1] for i in range(4))>0 else X[::-1]
    S=[tuple(x) for x in sens(A)]; B=sens(B)
    for i in range(4):
        p,q=B[i],B[(i+1)%4]; d=lambda x:(q[0]-p[0])*(x[1]-p[1])-(q[1]-p[1])*(x[0]-p[0]); T=[]
        for s,e in zip(S,S[1:]+S[:1]):
            ds,de=d(s),d(e)
            if ds>=0: T.append(s)
            if ds*de<0: t=ds/(ds-de); T.append((s[0]+(e[0]-s[0])*t,s[1]+(e[1]-s[1])*t))
        S=T
        if len(S)<3: return 0
    return abs(sum(a[0]*b[1]-b[0]*a[1] for a,b in zip(S,S[1:]+S[:1])))/2
def cherche(F,seuil=.12):
    R=[]
    for (a,P,n),(b,Q,m) in itertools.combinations(F,2):
        if n@m>.9995 and abs((Q[0]-P[0])@n)<seuil:
            s=aire(P,Q,n)
            if s>.05: R.append((round(s,2),round(abs((Q[0]-P[0])@n),3),a,b,(P.mean(0)).round(1).tolist()))
    return sorted(R,key=lambda r:-r[0])
if __name__=='__main__':
    B=[f for x,y,z in itertools.product((0,1),(0,1,2),(0,1)) if os.path.exists(M+f'radar_{x}{y}{z}.json') for f in faces(f'radar_{x}{y}{z}',np.array((x,y,z))*16.)]
    T=list(faces('radar_head',np.zeros(3)))
    for nom,F in (('SOCLE',B),('PARABOLE',T)):
        R=cherche(F); print(nom,len(F),'faces,',len(R),'conflits')
        for r in R[:40]: print('  ',*r)
