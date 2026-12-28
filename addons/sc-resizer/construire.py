#!/usr/bin/env python3
"""Construit sc-resizer-<version>.jar à l'octet près.

python3 construire.py <dossier des bibliothèques> <dossier de sortie>

Il faut un JDK 25 et, dans le dossier des bibliothèques : le jar client de Minecraft 26.2 et ses bibliothèques, Fabric Loader,
Fabric API (avec ses modules), Mixin, MixinExtras et le jar de SpaceCraft 0.4.0. Rien n'est téléchargé.
"""
import glob, hashlib, json, os, pathlib, subprocess, sys, tempfile, zipfile

ICI = pathlib.Path(__file__).resolve().parent
DATE = (2026, 12, 28, 0, 0, 0)          # date figée : même contenu, même empreinte


def compiler(dossier, ressources, libs):
    """Classes et ressources d'une partie, en {chemin dans le jar: octets}."""
    with tempfile.TemporaryDirectory() as t:
        chemins = [os.path.abspath(p) for p in sorted(glob.glob(libs + '/*'))]
        sources = sorted(str(p) for p in (dossier / 'src').rglob('*.java'))
        subprocess.run(['javac', '-proc:none', '--release', '25', '-nowarn', '-cp', os.pathsep.join(chemins), '-d', t, *sources], check=True)
        contenu = {}
        for racine in (pathlib.Path(t), dossier / ressources):
            contenu.update({p.relative_to(racine).as_posix(): p.read_bytes() for p in racine.rglob('*') if p.is_file()})
        return contenu


def ecrire(chemin, contenu):
    with zipfile.ZipFile(chemin, 'w', zipfile.ZIP_DEFLATED) as z:
        for nom, octets in sorted(contenu.items()):
            z.writestr(zipfile.ZipInfo(nom, DATE), octets, zipfile.ZIP_DEFLATED)
    print(hashlib.sha256(pathlib.Path(chemin).read_bytes()).hexdigest(), os.path.basename(chemin))


def version(contenu):
    return json.loads(contenu['fabric.mod.json'])['version']


libs, sortie = sys.argv[1], pathlib.Path(sys.argv[2])
sections = compiler(ICI / 'sections', 'ressources', libs)
petit = sortie / f'sc-addons-sections-{version(sections)}.jar'
ecrire(petit, sections)
resizer = compiler(ICI, 'res', libs)
resizer['META-INF/jars/' + petit.name] = petit.read_bytes()
ecrire(sortie / f'sc-resizer-{version(resizer)}.jar', resizer)
