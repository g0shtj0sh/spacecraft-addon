"""Dessine et génère les ressources de SpaceTractor. À lancer depuis Code/spacetractor."""
import json, os, sys
A='src/main/resources/assets/spacetractor/'; D='src/main/resources/data/'
for d in ('blockstates','items','lang','models/block','textures/block'): os.makedirs(A+d,exist_ok=True)
def dump(p,o):
    os.makedirs(os.path.dirname(p),exist_ok=True); json.dump(o,open(p,'w',encoding='utf-8'),indent=1,ensure_ascii=False)
sys.path.insert(0,'art'); import tracteur
tracteur.save(A+'textures/block/'); tracteur.models(dump,A)
dump(A+'lang/fr_fr.json',tracteur.FR); dump(A+'lang/en_us.json',tracteur.EN)
for t in('minecraft/tags/block/mineable/pickaxe','spacecraft/tags/block/grid_member'): dump(D+t+'.json',{'values':['spacetractor:tractor_beam']})
print('ok')
