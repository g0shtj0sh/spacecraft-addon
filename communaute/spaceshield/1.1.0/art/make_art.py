"""Dessine et génère les ressources de SpaceShield. À lancer depuis Code/spaceshield."""
import json, os, sys
A='src/main/resources/assets/spaceshield/'; D='src/main/resources/data/'
for d in ('blockstates','items','lang','models/block','textures/block','textures/effect'): os.makedirs(A+d,exist_ok=True)
def dump(p,o):
    os.makedirs(os.path.dirname(p),exist_ok=True); json.dump(o,open(p,'w',encoding='utf-8'),indent=1,ensure_ascii=False)
sys.path.insert(0,'art'); import bouclier, camouflage
bouclier.save(A); bouclier.models(dump,A)
camouflage.save(A); camouflage.models(dump,A)
dump(A+'lang/fr_fr.json',bouclier.FR|camouflage.FR); dump(A+'lang/en_us.json',bouclier.EN|camouflage.EN)
for t in('minecraft/tags/block/mineable/pickaxe','spacecraft/tags/block/grid_member'): dump(D+t+'.json',{'values':['spaceshield:shield_generator','spaceshield:cloak_generator']})
print('ok')
