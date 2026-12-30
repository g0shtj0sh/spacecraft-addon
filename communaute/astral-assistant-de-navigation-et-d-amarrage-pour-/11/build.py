"""Compilation et tests du client Astral 0.1.11."""
from pathlib import Path
import hashlib, json, os, subprocess, sys, tempfile, urllib.request, zipfile
os.chdir(Path(__file__).resolve().parent)
def read(url):
    with urllib.request.urlopen(url,timeout=120) as r:
        return r.read()
def sources():
    manifest=json.loads(read("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"))
    v=json.loads(read(next(e["url"] for e in manifest["versions"] if e["id"]=="26.2")))
    urls={"minecraft-26.2-client.jar":v["downloads"]["client"]["url"],
          "ecj.jar":"https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.44.0/ecj-3.44.0.jar"}
    for e in v["libraries"]:
        a=e.get("downloads",{}).get("artifact")
        if a:urls[a["url"].split("/")[-1]]=a["url"]
    return urls
def fabric(path):
    name,version=path.stem.rsplit("-",1)
    group="net/fabricmc/"
    if name=="mixinextras-fabric":group="io/github/llamalad7/"
    elif name not in ("fabric-loader","sponge-mixin"):group+="fabric-api/"
    return "https://maven.fabricmc.net/"+group+name+"/"+version+"/"+path.name
urls=None
for line in Path("dependances.sha256").read_text().splitlines():
    digest,file=line.split()
    p=Path(file)
    if not p.exists():
        if file=="sc.jar" or "--fetch" not in sys.argv:
            sys.exit("Fichier absent : "+file+" (voir README.md)")
        if urls is None:urls=sources()
        print("Téléchargement de",p.name)
        data=read(urls.get(p.name) or fabric(p))
        if hashlib.sha256(data).hexdigest()!=digest:sys.exit("Empreinte inattendue : "+file)
        p.parent.mkdir(exist_ok=True)
        p.write_bytes(data)
    if hashlib.sha256(p.read_bytes()).hexdigest()!=digest:sys.exit("Fichier différent : "+file)
java=os.environ.get("JAVA","java")
cp=os.pathsep.join(["sc.jar"]+[str(p) for p in sorted(Path("libs").glob("*.jar"))])
with tempfile.TemporaryDirectory() as out:
    files=[str(p) for d in ("src","tests") for p in Path(d).rglob("*.java")]
    subprocess.run([java,"-jar","ecj.jar","-25","-encoding","UTF-8","-proc:none","-nowarn",
                    "-classpath",cp,"-d",out,*files],check=True)
    subprocess.run([java,"-cp",out+os.pathsep+cp,"fr.astral.Checks"],check=True)
    jar=Path("build/Astral-client-0.1.11.jar")
    jar.parent.mkdir(exist_ok=True)
    with zipfile.ZipFile(jar,"w",zipfile.ZIP_DEFLATED) as z:
        for folder in (Path("client"),Path(out)):
            for p in sorted(folder.rglob("*")):
                if p.is_file() and p.name not in ("Order.class","Checks.class"):
                    z.write(p,p.relative_to(folder).as_posix())
    print(jar)
