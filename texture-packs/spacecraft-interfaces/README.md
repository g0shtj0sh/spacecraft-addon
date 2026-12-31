# SpaceCraft Interfaces : sources

Toutes les images du texture pack sont dessinées par ces scripts Python (Python 3, Pillow). Aucune image de départ.

```
python pack.py <assets/minecraft de Minecraft 26.2, extraits du jeu> <index des assets, .json> <dossier objects> <dossier du pack>
```

Les fichiers du jeu, à fournir soi-même, servent seulement à lire les noms, les tailles, les réglages d'animation et les traductions de 21 titres : aucun pixel n'est copié. Le script contrôle qu'aucune image d'interface n'est oubliée et que les cases d'inventaire sont au bon endroit.

- `base.py` : outils de dessin ; `ecrans.py`, `conteneurs.py` : écrans ; `elements.py` : boutons, icônes, menus ; `affichage.py` : affichage en jeu ; `logo.py`, `toile_logo.py` : logo.
- `texte.vsh`, `texte.fsh` (1.0.1) : programme qui dessine le texte normalement, même si un autre pack placé plus bas le remplace.

Licence : CC BY 4.0 (`LICENSE`). Non affilié à Mojang, Microsoft ni Oxilac.
