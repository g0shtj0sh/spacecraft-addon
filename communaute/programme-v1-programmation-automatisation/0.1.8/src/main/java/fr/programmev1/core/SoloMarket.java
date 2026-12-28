package fr.programmev1.core;

import java.util.*;
import static fr.programmev1.core.Market.*;

/**
 * Interactive single-player demonstration. All identities and credits are artificial.
 * It implements the menu and transactions without Minecraft; a small adapter renders its rows in chat.
 */
public final class SoloMarket {
    public record Segment(String text,String command,boolean suggest) {
        public Segment {Objects.requireNonNull(text);}
    }
    public record Row(List<Segment> parts) {public Row {parts=List.copyOf(parts);}}
    public record Page(List<Row> rows) {public Page {rows=List.copyOf(rows);}}
    private static final UUID BUYER=UUID.nameUUIDFromBytes("programme_v1:demo_buyer".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    private static final UUID SELLER=UUID.nameUUIDFromBytes("programme_v1:demo_developer".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    private static final String PREFIX="/programmarket";
    private static final Set<String> READ=Set.of("READ_DIAGNOSTICS");
    private static final int PAGE_SIZE=5, RELEASE_LIMIT=40, ORDER_LIMIT=100;
    private static final Set<String> CAPS=Set.of("READ_GRID","READ_STOCK","READ_ENERGY","READ_DIAGNOSTICS","CONTROL_DOORS","WRITE_DISPLAY");
    private enum Persona { BUYER, DEVELOPER }
    private Persona persona=Persona.BUYER;
    private static final Set<String> SELLER_COMMANDS=Set.of("developer","publish","review","preset","source","author","paramadd","paramremove","excerptadd","excerptclear","authorpreview");
    private static final Set<String> BUYER_COMMANDS=Set.of("market","details","trial","publicinfo","confirm","reserve","transaction","accept","refund","transactions","library","install","check","updates","manage","configure","setparam","start","stop","block","deployblock","blockparam","blockstart","blockstop","blockremove","blockconfigure");
    public record Target(String id,String label) {
        public Target {Objects.requireNonNull(id);Objects.requireNonNull(label);}
    }
    private record Deployment(VersionKey version, Map<String,String> values) {}
    private final Map<String,Deployment> deployments=new HashMap<>();
    private final Set<String> runningBlocks=new HashSet<>();
    private Target target;
    private Market market;
    private int preset=0;
    private final Map<VersionKey,Offer> offers=new LinkedHashMap<>();
    private final Map<UUID,Receipt> receipts=new LinkedHashMap<>();
    private final Set<VersionKey> installed=new HashSet<>();
    private final Map<VersionKey,String> sellerOwnSources=new HashMap<>();
    private final Map<VersionKey,PublicProgram> interfaces=new HashMap<>();
    private final Map<VersionKey,Map<String,String>> settings=new HashMap<>();
    private final Set<VersionKey> active=new HashSet<>();
    public SoloMarket(){reset();}
    private void reset(){
        market=new Market();offers.clear();receipts.clear();installed.clear();sellerOwnSources.clear();interfaces.clear();settings.clear();active.clear();deployments.clear();runningBlocks.clear();selectedVersions.clear();persona=Persona.BUYER;preset=0;
        market.grantDemoCredits(BUYER,1000);
        seedDiagnostic(new VersionKey("diagnostic",1,0),200,true);
        seedDiagnostic(new VersionKey("diagnostic",1,1),200,true);
        seedDiagnostic(new VersionKey("diagnostic",2,0),300,true);
        seed(new VersionKey("stock",1,0),150,"echo(\"Stock : exemple\")",Set.of("READ_STOCK"),true);
        seed(new VersionKey("energie",1,0),100,"echo(\"Energie : exemple\")",Set.of("READ_ENERGY"),false);
    }
    private void seed(VersionKey key,long price,String source,Set<String> caps,boolean approved) {
        Offer o=market.publish(SELLER,key,price,source,caps);
        PublicProgram pub=new PublicProgram();
        if(approved){pub.seal();o=market.review(key,true);}
        offers.put(key,o);sellerOwnSources.put(key,source);interfaces.put(key,pub);
    }
    private void seedDiagnostic(VersionKey key,long price,boolean approved) {
        String source="# Diagnostic de demonstration : interface GS\n"
            +"var seuil = param(\"seuil\")\n"
            +"var groupe = param(\"groupe\")\n"
            +"var alerte = param(\"alerte\")\n"
            +"var periode = param(\"periode\")\n"
            +"# Logique privee de demonstration\n"
            +"echo(\"Diagnostic\", groupe, seuil, alerte, periode)";
        seed(key,price,source,READ,false);
        PublicProgram pub=interfaces.get(key);
        pub.add(new PublicProgram.Parameter("seuil",PublicProgram.Kind.INT,"25",0,key.major()==2?80:100,List.of()));
        pub.add(new PublicProgram.Parameter("groupe",PublicProgram.Kind.TEXT,"Capteur",0,32,List.of()));
        pub.add(new PublicProgram.Parameter("alerte",PublicProgram.Kind.BOOL,"true",0,0,List.of()));
        pub.add(new PublicProgram.Parameter("periode",PublicProgram.Kind.ENUM,"10s",0,0,List.of("5s","10s","30s","60s")));
        pub.addExcerpt(source,2,3);
        if(approved){pub.seal();offers.put(key,market.review(key,true));}
    }
    private static Segment text(String s){return new Segment(s,null,false);}
    private static Segment button(String label,String cmd){return new Segment("["+label+"]",PREFIX+(cmd.isBlank()?"":" "+cmd),false);}
    private static Segment suggest(String label,String cmd){return new Segment("["+label+"]",PREFIX+" "+cmd,true);}
    private static Row row(Segment...s){return new Row(Arrays.asList(s));}
    private static Row line(String s){return row(text(s));}
    private static String key(VersionKey k){return k.listing()+" "+k.major()+" "+k.minor();}
    private static String version(VersionKey k){return k.listing()+" v"+k.major()+"."+k.minor();}
    private static int i(String s){return Integer.parseInt(s);}
    private static int page(String[] a){return a.length>1?Math.max(1,i(a[1])):1;}
    private static VersionKey v(String[] a){if(a.length<4)throw new IllegalArgumentException("precise l'ID et la version");return new VersionKey(a[1],i(a[2]),i(a[3]));}
    private static UUID tx(String[] a){if(a.length<2)throw new IllegalArgumentException("transaction manquante");return UUID.fromString(a[1]);}
    private Offer offer(VersionKey k){Offer o=offers.get(k);if(o==null)throw new IllegalArgumentException("version inconnue");return o;}
    private Receipt receipt(UUID id){Receipt r=receipts.get(id);if(r==null)throw new IllegalArgumentException("transaction inconnue");return r;}
    private List<Row> base(String title) {
        var rows=new ArrayList<Row>();
        rows.add(line("==== PROGRAMME_V1 | "+title+" | "+(persona==Persona.BUYER?"ACHETEUR":"DEVELOPPEUR")+" ===="));
        rows.add(line("SOLO DEMO | Acheteur : "+market.balance(BUYER)+" CC | Developpeur : "+market.balance(SELLER)+" CC | Sequestre : "+market.escrow()+" CC"));
        return rows;
    }
    private Page finish(List<Row> r){
        // Navigation at the bottom remains visible even with Minecraft's compact chat viewport.
        if(persona==Persona.BUYER){
            r.add(row(button("Market","market"),text(" "),button("Mes programmes","library"),text(" "),button("Mises a jour","updates")));
            r.add(row(button("Transactions","transactions"),text(" "),button("Aide","help"),text(" "),button("Passer en developpeur","role developer")));
        }else{
            r.add(row(button("Developpeur","developer"),text(" "),button("Aide","help"),text(" "),button("Passer en acheteur","role buyer")));
        }
        return new Page(r);
    }
    private Page home(){
        var r=base("ACCUEIL");r.add(line("Demo solo : le changement de role est explicite et simule deux comptes distincts."));
        r.add(line("Choisis un onglet. Le mode chat est disponible séparément."));
        r.add(row(persona==Persona.BUYER?button("Catalogue","market"):button("Publier / moderer","developer"),text(" "),button("Reinitialiser","reset")));
        r.add(row(button("Kit de test : scanner","kit")));return finish(r);
    }
    private static <T> List<T> slice(List<T> l,int p){int max=Math.max(1,(l.size()+PAGE_SIZE-1)/PAGE_SIZE);int start=(Math.min(Math.max(1,p),max)-1)*PAGE_SIZE;return l.subList(start,Math.min(l.size(),start+PAGE_SIZE));}
    private static void nav(List<Row> r,String cmd,int p,int size){
        int max=Math.max(1,(size+PAGE_SIZE-1)/PAGE_SIZE);p=Math.min(Math.max(1,p),max);
        var s=new ArrayList<Segment>();if(p>1)s.add(button("Precedent",cmd+" "+(p-1)));s.add(text(" Page "+p+"/"+max+" "));if(p<max)s.add(button("Suivant",cmd+" "+(p+1)));r.add(new Row(s));
    }
    private Page catalog(int page){
        var r=base("MARKET");var list=market.catalog();
        if(list.isEmpty())r.add(line("Aucun programme approuve."));
        for(Offer o:slice(list,page)) {
            boolean licensed=market.canRun(BUYER,o.key(),o.capabilities());
            r.add(row(text(version(o.key())+" | "+(licensed?"INCLUS":o.price()+" CC")+" | "),button("Details","details "+key(o.key()))));
        }
        nav(r,"market",page,list.size());return finish(r);
    }
    private Page details(VersionKey k){
        Offer o=offer(k);var r=base("FICHE");
        if(!o.approved()){r.add(line("Cette version n'est pas validee pour la vente."));return finish(r);}
        r.add(line(version(k)+" | "+o.price()+" CC | Developpeur DEMO"));
        r.add(line("Empreinte SHA-256 : "+o.hash()));
        r.add(line("Permissions demandees : "+String.join(", ",new TreeSet<>(o.capabilities()))));
        r.add(line("Revue : approuvee en demonstration (pas d'analyse du code)."));
        r.add(line("Version mineure dans la meme licence : incluse si droits compatibles. Nouvelle version majeure : achat distinct."));
        r.add(line("Code prive | "+manifest(k).parameters().size()+" parametres modifiables | "+manifest(k).excerpts().size()+" extraits publics"));
        r.add(row(button("Parametres et extraits","publicinfo "+key(k)),text(" "),button("Apercu","trial "+key(k))));
        r.add(row(market.canRun(BUYER,k,o.capabilities())?button("Installer","install "+key(k)):button("Acheter","confirm "+key(k)),text(" "),button("Retour","market")));
        return finish(r);
    }
    private Page trial(VersionKey k){Offer o=offer(k);if(!o.approved())throw new IllegalStateException("fiche non approuvee");
        var r=base("APERCU SANS EXECUTION");r.add(line(version(k)+" | aucun credit debite"));
        r.add(line("Simulation : affichage d'un resultat de demonstration ; le vrai script GS n'est pas execute."));
        r.add(line("Privileges annonces : "+String.join(", ",new TreeSet<>(o.capabilities()))));
        r.add(row(button("Retour fiche","details "+key(k))));return finish(r);}
    private Page confirm(VersionKey k){
        Offer o=offer(k);if(!o.approved())throw new IllegalStateException("fiche non approuvee");
        var r=base("CONFIRMER L'ACHAT");r.add(line(version(k)+" : "+o.price()+" CC places en sequestre jusqu'a la validation."));
        r.add(line("Autorisations donnees : "+String.join(", ",new TreeSet<>(o.capabilities()))));
        r.add(row(button("Accepter prix et droits","reserve "+key(k)+" "+o.hash()),text(" "),button("Annuler","details "+key(k))));
        return finish(r);
    }
    private Page reserve(VersionKey k,String hash){
        Offer o=offer(k);if(!o.hash().equals(hash))throw new SecurityException("la fiche a change : relire avant achat");
        if(receipts.size()>=ORDER_LIMIT)throw new IllegalStateException("limite demo de transactions atteinte ; reinitialiser");
        Receipt rc=market.reserve(BUYER,k,o.capabilities(),UUID.randomUUID());receipts.put(rc.id(),rc);return transaction(rc.id());
    }
    private Page transaction(UUID id){
        Receipt rc=receipt(id);var r=base("TRANSACTION");r.add(line(version(rc.version())+" | "+rc.price()+" CC | "+state(rc.state())));
        r.add(line("Reference : "+id));
        if(rc.state()==State.ESCROW){r.add(line("Le vendeur n'a pas encore recu les credits."));r.add(row(button("Valider l'achat","accept "+id),text(" "),button("Demander remboursement","refund "+id)));}
        else if(rc.state()==State.SETTLED)r.add(row(button("Installer","install "+key(rc.version())),text(" "),button("Mes programmes","library")));
        else r.add(row(button("Retour catalogue","market")));
        return finish(r);
    }
    private static String state(State s){return switch(s){case ESCROW->"EN SEQUESTRE";case SETTLED->"ACHAT VALIDE";case REFUNDED->"REMBOURSE";};}
    private Page settle(UUID id,boolean yes){receipt(id);Receipt rc=market.settle(BUYER,id,yes);receipts.put(id,rc);return transaction(id);}
    private Page transactions(int p){
        var r=base("TRANSACTIONS");var list=new ArrayList<>(receipts.values());Collections.reverse(list);
        if(list.isEmpty())r.add(line("Aucune transaction."));
        for(Receipt rc:slice(list,p))r.add(row(text(version(rc.version())+" | "+rc.price()+" CC | "+state(rc.state())+" "),button("Voir","transaction "+rc.id())));
        nav(r,"transactions",p,list.size());return finish(r);
    }
    private Page library(int p){
        var r=base("MES PROGRAMMES");var list=market.catalog().stream().filter(o->market.canRun(BUYER,o.key(),o.capabilities())).toList();
        if(list.isEmpty())r.add(line("Aucune licence. Achete d'abord un programme."));
        for(Offer o:slice(list,p)){
            boolean isInstalled=installed.contains(o.key());
            r.add(row(text(version(o.key())+(isInstalled?(active.contains(o.key())?" | ACTIF (demo) ":" | ARRETE (demo) "):" | LICENCE ACTIVE ")),
                isInstalled?button("Gerer","manage "+key(o.key())):button("Installer","install "+key(o.key())),
                target==null?text(""):deployments.containsKey(target.id())?button("Bloc cible","block"):button("Deployer ici","deployblock "+key(o.key()))));
        }
        nav(r,"library",p,list.size());return finish(r);
    }
    private Page install(VersionKey k){
        Offer o=offer(k);if(!market.canRun(BUYER,k,o.capabilities()))throw new SecurityException("licence absente ou autorisations non accordees");
        // Verify the exact version and access in the trusted service without exposing the source.
        market.sourceForTrustedRuntime(BUYER,k,o.capabilities());
        if(!installed.contains(k)){
            VersionKey previous=installed.stream().filter(x->x.listing().equals(k.listing())).findFirst().orElse(null);
            Map<String,String> next=manifest(k).defaults();
            // Values migrate only for explicitly exposed, compatible settings. Never migrate private code.
            if(previous!=null){
                Map<String,String> old=settings.getOrDefault(previous,Map.of());
                for(var param:manifest(k).parameters())if(old.containsKey(param.name())){
                    try{
                        if(manifest(previous).parameter(param.name()).kind()==param.kind())next.put(param.name(),param.validate(old.get(param.name())));
                    }catch(RuntimeException ignored){}
                }
            }
            installed.removeIf(x->x.listing().equals(k.listing()));
            active.removeIf(x->x.listing().equals(k.listing()));
            installed.add(k);settings.put(k,next);
        }
        var r=base("INSTALLATION DE DEMONSTRATION");r.add(line(version(k)+" | licence et droits verifies."));
        r.add(line("Installation simulee : le bloc programmable et l'interpreteur GS ne sont pas modifies."));
        r.add(row(button("Configurer / activer","manage "+key(k)),text(" "),button("Tester la licence","check "+key(k)),text(" "),button("Mises a jour","updates")));return finish(r);
    }
    private Page check(VersionKey k){
        Offer o=offer(k);var r=base("CONTROLE DE LICENCE");
        boolean ok=market.canRun(BUYER,k,o.capabilities());r.add(line(version(k)+" : "+(ok?"AUTORISE":"REFUSE")));
        r.add(line("Source privee conservee par le service ; seuls les extraits choisis sont publics. Execution GS reelle non reliee."));
        r.add(row(button("Mes programmes","library")));return finish(r);
    }
    private Page updates(int p){
        var r=base("MISES A JOUR");Set<String> owned=new HashSet<>();
        for(Offer o:market.catalog())if(market.canRun(BUYER,o.key(),o.capabilities()))owned.add(o.key().listing());
        List<Offer> list=market.catalog().stream().filter(o->owned.contains(o.key().listing())&&!installed.contains(o.key())).toList();
        if(list.isEmpty())r.add(line("Achete un programme pour voir ses versions."));
        for(Offer o:slice(list,p)){
            boolean licensed=market.canRun(BUYER,o.key(),o.capabilities());
            r.add(row(text(version(o.key())+" | "+(licensed?"INCLUSE":o.price()+" CC")+" "),
                licensed?button("Installer","install "+key(o.key())):button("Acheter / details","details "+key(o.key()))));
        }
        nav(r,"updates",p,list.size());return finish(r);
    }
    private Page developer(int p){
        var r=base("DEVELOPPEUR");r.add(line("Compte vendeur fictif ; moderation simulee accessible au joueur solo. Suspendre une version bloque aussi ses licences."));
        r.add(row(button("Publier un exemple","preset"),text(" "),suggest("Publier un script","publish mon_programme 1 0 120 READ_GRID echo(1)")));
        var list=new ArrayList<>(offers.values());Collections.reverse(list);
        for(Offer o:slice(list,p)){
            r.add(row(text(version(o.key())+" | "+o.price()+" CC | "+(o.approved()?"EN VENTE":"HORS VENTE")+" "),
              button(o.approved()?"Suspendre (demo)":"Approuver (demo)","review "+key(o.key())+" "+(o.approved()?"off":"on")),
              text(" "),button("Configurer la fiche","author "+key(o.key())),text(" "),button("Source vendeur","source "+key(o.key()))));
        }
        nav(r,"developer",p,list.size());r.add(line("Les anciennes versions sont immuables : publie une nouvelle version pour une mise a jour."));return finish(r);
    }
    private Page publish(String[] a){
        if(a.length<7)throw new IllegalArgumentException("publish ID majeur mineur prix DROITS code");
        if(!a[1].matches("[a-z0-9_]{1,32}"))throw new IllegalArgumentException("ID : lettres minuscules, chiffres, _ (32 max)");
        if(offers.size()>=RELEASE_LIMIT)throw new IllegalStateException("limite demo de versions atteinte");
        var k=v(a);long price=Long.parseLong(a[4]);
        Set<String> caps=new HashSet<>(Arrays.asList(a[5].split(",")));if(!CAPS.containsAll(caps))throw new IllegalArgumentException("permissions inconnues");
        String source=String.join(" ",Arrays.copyOfRange(a,6,a.length));if(source.length()>8000)throw new IllegalArgumentException("script trop long");
        seed(k,price,source,caps,false);var r=base("PUBLICATION");r.add(line(version(k)+" creee, non approuvee."));
        r.add(row(button("Parametres / extraits","author "+key(k)),text(" "),button("Approuver (demo)","review "+key(k)+" on"),text(" "),button("Developpeur","developer")));return finish(r);
    }
    private Page review(VersionKey k,String choice){if(!Set.of("on","off").contains(choice))throw new IllegalArgumentException("on ou off");
        offer(k);
        if(choice.equals("on"))manifest(k).seal();else {active.remove(k);runningBlocks.removeIf(id->deployments.get(id).version().equals(k));}
        offers.put(k,market.review(k,choice.equals("on")));return developer(1);}
    private Page preset(){
        if(offers.size()>=RELEASE_LIMIT)throw new IllegalStateException("limite demo de versions atteinte");
        VersionKey k;do{k=new VersionKey("exemple_"+(++preset),1,0);}while(offers.containsKey(k));
        seedDiagnostic(k,120,false);var r=base("PUBLICATION");r.add(line(version(k)+" creee. Elle reste hors vente jusqu'a la moderation."));
        r.add(row(button("Parametres / extraits","author "+key(k)),text(" "),button("Approuver (demo)","review "+key(k)+" on"),text(" "),button("Retour","developer")));return finish(r);
    }
    private Page source(VersionKey k){
        offer(k);var r=base("ESPACE VENDEUR");r.add(line("Code de la version "+version(k)+" (compte vendeur simule)."));
        // The same solo host plays both roles. Source is never part of buyer/catalogue pages.
        String src=sellerOwnSources.get(k);r.add(line(src.length()>500?src.substring(0,500)+"...":src));
        r.add(row(button("Retour vendeur","developer")));return finish(r);
    }
    private PublicProgram manifest(VersionKey k){offer(k);return Objects.requireNonNull(interfaces.get(k));}
    private void requireInstalled(VersionKey k){
        Offer o=offer(k);
        if(!market.canRun(BUYER,k,o.capabilities())){active.remove(k);throw new SecurityException("licence absente ou suspendue");}
        if(!installed.contains(k))throw new SecurityException("installe d abord cette version");
    }
    private Page publicInfo(VersionKey k,boolean authorPreview){
        Offer o=offer(k);
        if(!authorPreview&&!o.approved())throw new SecurityException("fiche hors vente");
        var r=base(authorPreview?"APERCU DE LA VUE ACHETEUR":"INTERFACE PUBLIQUE");
        PublicProgram pub=manifest(k);
        r.add(line(version(k)+" | SOURCE PRIVEE / EXTRAITS EN LECTURE SEULE"));
        if(pub.parameters().isEmpty())r.add(line("Aucun parametre modifiable."));
        for(var p:pub.parameters())r.add(line(p.name()+" : "+p.initial()+" ("+p.constraints()+")"));
        if(pub.excerpts().isEmpty())r.add(line("Aucun extrait rendu public."));
        for(var e:pub.excerpts()){
            r.add(line("--- Extrait autorise L"+e.first()+"-"+e.last()+" ---"));
            for(int j=0;j<e.lines().size();j++)r.add(line((e.first()+j)+" | "+e.lines().get(j)));
        }
        r.add(line("Le reste du code ne figure jamais dans cette vue."));
        r.add(row(authorPreview?button("Retour fiche vendeur","author "+key(k)):button("Retour fiche","details "+key(k))));return finish(r);
    }
    private Page manage(VersionKey k){
        requireInstalled(k);var r=base("GERER MON PROGRAMME");
        r.add(line(version(k)+" | "+(active.contains(k)?"ACTIF (SIMULATION)":"ARRETE")));
        r.add(line("Code prive. Aucun acces aux variables internes."));
        r.add(row(button("Configurer","configure "+key(k)),text(" "),active.contains(k)?button("Arreter","stop "+key(k)):button("Mettre en fonctionnement","start "+key(k))));
        r.add(row(button("Extraits autorises","publicinfo "+key(k)),text(" "),button("Tester la licence","check "+key(k))));
        r.add(row(button("Deployer sur un bloc","block")));
        r.add(line("Le programme n'est pas execute dans un bloc GS dans cette demo."));
        return finish(r);
    }
    private Page configure(VersionKey k){
        requireInstalled(k);var r=base("PARAMETRES MODIFIABLES");
        r.add(line(version(k)+" | "+(active.contains(k)?"ACTIF (DEMO)":"ARRETE")));
        Map<String,String> values=settings.get(k);
        if(manifest(k).parameters().isEmpty())r.add(line("Aucun parametre n'a ete ouvert par le developpeur."));
        for(var p:manifest(k).parameters()){
            String value=values.get(p.name()),cmd="setparam "+key(k)+" "+p.name()+" ";
            List<Segment> line=new ArrayList<>();line.add(text(p.name()+" = "+value+" ("+p.constraints()+") "));
            if(p.kind()==PublicProgram.Kind.BOOL)line.add(button("Basculer",cmd+(!Boolean.parseBoolean(value))));
            else if(p.kind()==PublicProgram.Kind.ENUM){
                var choices=p.options();int index=choices.indexOf(value);line.add(button("Suivant",cmd+choices.get((index+1)%choices.size())));
            }else line.add(suggest("Modifier",cmd+value));
            r.add(new Row(line));
        }
        r.add(line("Les autres variables restent inaccessibles. Les valeurs sont validees par le service."));
        r.add(row(button("Retour / activation","manage "+key(k))));
        return finish(r);
    }
    private Page setParam(VersionKey k,String name,String value){
        requireInstalled(k);var p=manifest(k).parameter(name);
        String checked=p.validate(value);settings.get(k).put(name,checked);return configure(k);
    }
    private Page activate(VersionKey k,boolean on){
        requireInstalled(k);
        if(on){Offer o=offer(k);market.sourceForTrustedRuntime(BUYER,k,o.capabilities());active.add(k);}
        else active.remove(k);
        return manage(k);
    }
    private Page author(VersionKey k){
        var pub=manifest(k);var r=base("FICHE DEVELOPPEUR");
        r.add(line(version(k)+(pub.sealed()?" | VERSION FIGEE":" | BROUILLON")));
        r.add(line("Le code reste prive. Tu choisis les parametres ouverts et les lignes publiques."));
        for(var p:pub.parameters())r.add(row(text(p.name()+" : "+p.initial()+" ("+p.constraints()+") "),pub.sealed()?text(""):button("Retirer","paramremove "+key(k)+" "+p.name())));
        for(var e:pub.excerpts())r.add(line("Extrait public L"+e.first()+"-"+e.last()));
        if(!pub.sealed()){
            r.add(row(suggest("Ajouter entier","paramadd "+key(k)+" seuil2 int 25 0 100"),text(" "),suggest("Ajouter texte","paramadd "+key(k)+" groupe2 text Capteur 32")));
            r.add(row(suggest("Ajouter booleen","paramadd "+key(k)+" notification bool true"),text(" "),suggest("Ajouter choix","paramadd "+key(k)+" mode enum auto auto,manuel")));
            r.add(row(suggest("Choisir lignes publiques","excerptadd "+key(k)+" 2 3"),text(" "),button("Effacer extraits","excerptclear "+key(k))));
            r.add(line("Extraits limites : 3 blocs, 5 lignes chacun et jamais toutes les lignes. Attention aux secrets contenus dans les lignes choisies."));
        }
        r.add(row(button("Apercu acheteur","authorpreview "+key(k)),text(" "),button("Retour vendeur","developer")));
        return finish(r);
    }
    private Target requireTarget(){
        if(target==null)throw new IllegalStateException("Aucun bloc valide. Ferme le menu, vise ton bloc programmable et presse M.");
        return target;
    }
    private Deployment requireDeployment(){
        Target t=requireTarget();Deployment d=deployments.get(t.id());
        if(d==null)throw new IllegalStateException("Aucun programme deploye sur ce bloc.");
        Offer o=offer(d.version());
        if(!market.canRun(BUYER,d.version(),o.capabilities())){
            runningBlocks.remove(t.id());throw new SecurityException("Licence absente ou suspendue.");
        }
        return d;
    }
    private Page blockPage(){
        var r=base("BLOC PROGRAMMABLE");
        if(target==null){
            r.add(line("Aucun bloc selectionne. Ferme cet ecran, vise un bloc programmable SpaceCraft que tu possedes et presse M."));
            r.add(line("Le premier test fonctionne sur les blocs fixes du monde solo."));
            return finish(r);
        }
        r.add(line("Bloc cible : "+target.label()));
        r.add(line("Liaison de demonstration : le code GS d'origine reste intact."));
        Deployment d=deployments.get(target.id());
        if(d!=null){
            Offer o=offer(d.version());boolean valid=market.canRun(BUYER,d.version(),o.capabilities());
            if(!valid)runningBlocks.remove(target.id());
            r.add(line(version(d.version())+" | "+(!valid?"LICENCE SUSPENDUE":runningBlocks.contains(target.id())?"ACTIF (SIMULATION)":"ARRETE")));
            if(valid){
                r.add(row(button("Configurer","blockconfigure"),text(" "),button(runningBlocks.contains(target.id())?"Arreter":"Activer (demo)",runningBlocks.contains(target.id())?"blockstop":"blockstart")));
                r.add(row(button("Extraits autorises","publicinfo "+key(d.version()))));
            }
            r.add(row(button("Retirer la liaison","blockremove")));
        }else{
            r.add(line("Aucun programme lie. Choisis une version possedee :"));
            var available=market.catalog().stream().filter(o->market.canRun(BUYER,o.key(),o.capabilities())).toList();
            if(available.isEmpty())r.add(row(button("Acheter dans le Market","market")));
            for(Offer o:available)r.add(row(text(version(o.key())+" "),button("Deployer","deployblock "+key(o.key()))));
        }
        return finish(r);
    }
    private Page deployBlock(VersionKey k){
        Target t=requireTarget();Offer o=offer(k);
        if(!market.canRun(BUYER,k,o.capabilities()))throw new SecurityException("Licence absente ou suspendue.");
        if(deployments.containsKey(t.id()))throw new IllegalStateException("Retire d'abord la liaison existante.");
        if(deployments.size()>=64)throw new IllegalStateException("Limite de 64 liaisons demo.");
        market.sourceForTrustedRuntime(BUYER,k,o.capabilities());
        var values=manifest(k).defaults();
        if(installed.contains(k))values.putAll(settings.get(k));
        deployments.put(t.id(),new Deployment(k,values));
        return blockPage();
    }
    private Page blockConfigure(){
        var d=requireDeployment();var r=base("PARAMETRES DU BLOC");
        r.add(line(target.label()+" | "+version(d.version())));
        for(var p:manifest(d.version()).parameters()){
            String value=d.values().get(p.name()),cmd="blockparam "+p.name()+" ";
            Segment control;
            if(p.kind()==PublicProgram.Kind.BOOL)control=button("Basculer",cmd+(!Boolean.parseBoolean(value)));
            else if(p.kind()==PublicProgram.Kind.ENUM){
                var choices=p.options();control=button("Suivant",cmd+choices.get((choices.indexOf(value)+1)%choices.size()));
            }else control=suggest("Modifier",cmd+value);
            r.add(row(text(p.name()+" = "+value+" ("+p.constraints()+") "),control));
        }
        r.add(line("Reglages propres a ce bloc. Le code prive n'est pas affiche."));
        r.add(row(button("Retour au bloc","block")));return finish(r);
    }
    /** The target comes only from the trusted integrated-server validator. */
    public synchronized Page targeted(String command,Target verified){
        Target previous=target;target=verified;
        try{return command(command);}finally{target=previous;}
    }
    private final Map<String,VersionKey> selectedVersions=new HashMap<>();
    private Page simplePage(String title,List<Row> body){
        var r=new ArrayList<Row>();r.add(line(title));
        r.add(line("Solde : "+market.balance(BUYER)+" CC  |  Vendeur : "+market.balance(SELLER)+" CC (démo)"));r.addAll(body);
        return new Page(r);
    }
    private static String display(VersionKey k){
        String n=k.listing().replace('_',' ');return Character.toUpperCase(n.charAt(0))+n.substring(1)+"  v"+k.major()+"."+k.minor();
    }
    private Page shop(){
        var r=new ArrayList<Row>();
        for(Offer o:market.catalog()){
            boolean bought=market.canRun(BUYER,o.key(),o.capabilities());
            r.add(row(text(display(o.key())+"   |   "+(bought?"ACHETÉ":o.price()+" CC")),
                bought?button("Voir","simpledetail "+key(o.key())):button("Acheter","simpledetail "+key(o.key()))));
        }
        if(r.isEmpty())r.add(line("Aucun programme en vente."));
        return simplePage("ACHETER",r);
    }
    private Page simpleDetail(VersionKey k){
        Offer o=offer(k);if(!o.approved())throw new SecurityException("Version indisponible.");
        var r=new ArrayList<Row>();boolean bought=market.canRun(BUYER,k,o.capabilities());
        r.add(line(display(k)));r.add(line(bought?"Licence acquise. Installe depuis Scripts dans le bloc programmable.":"Prix : "+o.price()+" CC"));
        if(!bought)r.add(row(button("Confirmer l'achat","simplebuy "+key(k)+" "+o.hash()),button("Retour","shop")));
        else r.add(row(button("Retour","shop")));
        r.add(line("Démo : le programme utilise les droits du bloc."));
        r.add(line("Code privé · "+manifest(k).parameters().size()+" paramètres configurables dans le bloc."));
        for(var excerpt:manifest(k).excerpts())for(String code:excerpt.lines())r.add(line(code));
        return simplePage("FICHE PROGRAMME",r);
    }
    private Page simpleBuy(VersionKey k,String hash){
        Offer o=offer(k);if(!o.hash().equals(hash))throw new SecurityException("Fiche modifiée. Relis-la.");
        if(receipts.size()>=ORDER_LIMIT)throw new IllegalStateException("Limite de transactions.");
        if(market.canRun(BUYER,k,o.capabilities()))return simpleDetail(k);
        Receipt reserved=market.reserve(BUYER,k,o.capabilities(),UUID.randomUUID());
        receipts.put(reserved.id(),reserved);
        Receipt rc=market.settle(BUYER,reserved.id(),true);receipts.put(rc.id(),rc);
        if(rc.state()!=State.SETTLED)throw new IllegalStateException("Achat refusé, remboursement effectué.");
        selectedVersions.put(k.listing(),k);
        return simplePage("ACHAT RÉUSSI",List.of(line(display(k)+" acheté."),
            line("Bloc programmable vide → Scripts → Achetés → Installer."),row(button("Retour","shop"))));
    }
    private Page simpleUpdates(){
        var r=new ArrayList<Row>();
        for(Offer o:market.catalog()){
            VersionKey current=selectedVersions.get(o.key().listing());
            if(current==null||o.key().major()<current.major()||o.key().major()==current.major()&&o.key().minor()<=current.minor())continue;
            boolean licensed=market.canRun(BUYER,o.key(),o.capabilities());
            r.add(row(text(display(o.key())+"   |   "+(licensed?"INCLUSE":o.price()+" CC")),
                licensed?button("Acquérir la mise à jour","simpleupdate "+key(o.key())):button("Acheter","simpledetail "+key(o.key()))));
        }
        if(r.isEmpty())r.add(line("Aucune mise à jour disponible pour tes achats."));
        r.add(line("Les blocs déjà installés restent sur leur version. Installe la nouvelle version depuis le bloc."));
        return simplePage("MISES À JOUR",r);
    }
    public synchronized Page simplePublication(String id,int major,int minor,long price,String source){
        return simplePublication(id,major,minor,price,source,rendered->{});
    }
    public synchronized Page simplePublication(String id,int major,int minor,long price,String source,java.util.function.Consumer<String> compilerCheck){
        try{
            VersionKey k=new VersionKey(id,major,minor);
            if(!id.matches("[a-z0-9_]{1,32}")||offers.size()>=RELEASE_LIMIT)throw new IllegalArgumentException("Nom ou limite invalide.");
            PublicProgram pub=new PublicProgram();
            // Optional explicit parameter definitions in personal GS comments.
            for(String line:source.split("\\R")){
                String l=line.strip();
                if(l.startsWith("# @public ")){
                    String[] range=l.substring(10).strip().split("\\s+");if(range.length!=2)throw new IllegalArgumentException("# @public début fin");
                    pub.addExcerpt(source,Integer.parseInt(range[0]),Integer.parseInt(range[1]));continue;
                }
                if(!l.startsWith("# @param "))continue;
                String[] args=("paramadd "+key(k)+" "+l.substring(9)).split("\\s+");pub.add(PublicProgram.Parameter.parse(args));
            }
            // Validate typed defaults and compile in the native adapter before creating the offer.
            compilerCheck.accept(ProtectedSource.render(source,pub,pub.defaults()));
            seed(k,price,source,Set.of("READ_GRID","CONTROL_DOORS","WRITE_DISPLAY"),false);
            interfaces.put(k,pub);pub.seal();offers.put(k,market.review(k,true));
            return simplePage("MIS EN VENTE",List.of(line(display(k)+" · "+price+" CC"),line("Publication solo approuvée en démo."),row(button("Retour aux achats","shop"))));
        }catch(RuntimeException e){return simplePage("PUBLICATION REFUSÉE",List.of(line(Objects.toString(e.getMessage(),"Erreur"))));}
    }
    public synchronized Page simple(String input){
        String[] a=input.split("\\s+");
        try{return switch(a[0]){
            case "shop"->shop();
            case "simpledetail"->simpleDetail(v(a));
            case "simplebuy"->{if(a.length!=5)throw new IllegalArgumentException("Confirmation requise");yield simpleBuy(v(a),a[4]);}
            case "simpleupdates"->simpleUpdates();
            case "simpleupdate"->{VersionKey k=v(a);if(!licensed(k))throw new SecurityException("Licence absente");selectedVersions.put(k.listing(),k);yield simpleUpdates();}
            default->throw new IllegalArgumentException("Action inconnue.");
        };}catch(RuntimeException e){return simplePage("ACTION REFUSÉE",List.of(line(Objects.toString(e.getMessage(),"Erreur")),row(button("Retour","shop"))));}
    }
    // Server-only data, never included in the Market GUI responses.
    public record RuntimeSpec(VersionKey version,String source) {}
    public synchronized List<VersionKey> accessibleVersions(){
        return market.catalog().stream().filter(o->market.canRun(BUYER,o.key(),o.capabilities())).map(Offer::key).toList();
    }
    private Page contextPage(String title,List<Row> body){
        var rows=new ArrayList<Row>();rows.add(line(title));rows.add(line("Bloc programmable · scripts protégés"));rows.addAll(body);return new Page(rows);
    }
    public synchronized Page blockPortal(Target t,String state){
        var r=new ArrayList<Row>();r.add(line("Bloc : "+t.label()));
        if(!state.isBlank())r.add(line(state));
        Deployment d=deployments.get(t.id());
        if(d!=null&&licensed(d.version())){
            r.add(line(display(d.version())+" · installé"));
            r.add(line("Rouvre le bloc pour modifier ses paramètres et l’exécuter."));
            r.add(row(button("Retirer","ctxremove")));
        }else if(d!=null)r.add(row(text("Licence indisponible."),button("Retirer","ctxremove")));
        for(VersionKey k:accessibleVersions()){
            if(d!=null&&d.version().equals(k))continue;
            r.add(row(text(display(k)),button(d==null?"Installer":"Changer de version","ctxinstall "+key(k))));
        }
        if(accessibleVersions().isEmpty())r.add(line("Aucun programme acheté. Utilise M pour en acquérir."));
        return contextPage("PROGRAMMES ACHETÉS",r);
    }
    public record NativeField(String name,String kind,String value,String constraint,int min,int max,List<String> options) {
        public NativeField { options=List.copyOf(options); }
    }
    public record NativeForm(String targetId,VersionKey version,String title,List<NativeField> fields,List<String> excerpts) {
        public NativeForm { fields=List.copyOf(fields);excerpts=List.copyOf(excerpts); }
        public Map<String,String> values(){
            Map<String,String> v=new LinkedHashMap<>();
            fields.forEach(f->v.put(f.name(),f.value()));return Collections.unmodifiableMap(v);
        }
    }
    public synchronized NativeForm nativeForm(Target t){
        Deployment d=deployments.get(t.id());
        if(d==null||!licensed(d.version()))return null;
        var manifest=manifest(d.version());var fields=new ArrayList<NativeField>();var excerpts=new ArrayList<String>();
        for(var p:manifest.parameters())fields.add(new NativeField(p.name(),p.kind().name(),d.values().get(p.name()),p.constraints(),p.min(),p.max(),p.options()));
        for(var excerpt:manifest.excerpts())excerpts.addAll(excerpt.lines());
        return new NativeForm(t.id(),d.version(),display(d.version()),fields,excerpts);
    }
    private Map<String,String> validatedForm(Target t,VersionKey expected,Map<String,String> baseline,Map<String,String> proposed){
        Deployment d=deployments.get(t.id());if(d==null||!licensed(d.version())||!d.version().equals(expected))
            throw new SecurityException("Programme ou version modifié. Rouvre le bloc.");
        if(!d.values().equals(baseline))throw new IllegalStateException("Paramètres modifiés ailleurs. Rouvre le bloc.");
        if(!d.values().keySet().equals(proposed.keySet()))throw new SecurityException("Champs non autorisés ou manquants.");
        var result=new LinkedHashMap<String,String>();
        for(var p:manifest(expected).parameters())result.put(p.name(),p.validate(proposed.get(p.name())));
        return result;
    }
    public synchronized RuntimeSpec previewNativeForm(Target t,VersionKey expected,Map<String,String> baseline,Map<String,String> proposed){
        var values=validatedForm(t,expected,baseline,proposed);
        return new RuntimeSpec(expected,ProtectedSource.render(market.sourceForTrustedRuntime(BUYER,expected,offer(expected).capabilities()),manifest(expected),values));
    }
    public synchronized void commitNativeForm(Target t,VersionKey expected,Map<String,String> baseline,Map<String,String> proposed){
        var values=validatedForm(t,expected,baseline,proposed);
        previewNativeForm(t,expected,baseline,proposed);
        deployments.put(t.id(),new Deployment(expected,values));
    }
    public synchronized RuntimeSpec prospective(Target t,VersionKey k){
        Offer o=offer(k);String source=market.sourceForTrustedRuntime(BUYER,k,o.capabilities());
        var values=manifest(k).defaults();
        Deployment old=deployments.get(t.id());
        if(old!=null&&old.version().listing().equals(k.listing()))for(var p:manifest(k).parameters()){
            try{if(old.values().containsKey(p.name()))values.put(p.name(),p.validate(old.values().get(p.name())));}catch(RuntimeException ignored){}
        }
        return new RuntimeSpec(k,ProtectedSource.render(source,manifest(k),values));
    }
    public synchronized void commitRuntime(Target t,VersionKey k){
        prospective(t,k);var values=manifest(k).defaults();Deployment old=deployments.get(t.id());
        if(old!=null&&old.version().listing().equals(k.listing()))for(var p:manifest(k).parameters()){
            try{if(old.values().containsKey(p.name()))values.put(p.name(),p.validate(old.values().get(p.name())));}catch(RuntimeException ignored){}
        }
        if(old==null&&deployments.size()>=64)throw new IllegalStateException("Limite de 64 programmes liés.");
        deployments.put(t.id(),new Deployment(k,values));
    }
    public synchronized RuntimeSpec runtime(Target t){
        Deployment d=deployments.get(t.id());if(d==null)return null;
        Offer o=offer(d.version());if(!market.canRun(BUYER,d.version(),o.capabilities()))return null;
        return new RuntimeSpec(d.version(),ProtectedSource.render(market.sourceForTrustedRuntime(BUYER,d.version(),o.capabilities()),manifest(d.version()),d.values()));
    }
    public synchronized RuntimeSpec previewRuntimeParameter(Target t,String name,String value){
        Deployment d=deployments.get(t.id());if(d==null||!licensed(d.version()))throw new SecurityException("Licence indisponible.");
        var values=new LinkedHashMap<>(d.values());values.put(name,manifest(d.version()).parameter(name).validate(value));
        return new RuntimeSpec(d.version(),ProtectedSource.render(market.sourceForTrustedRuntime(BUYER,d.version(),offer(d.version()).capabilities()),manifest(d.version()),values));
    }
    public synchronized RuntimeSpec changeRuntimeParameter(Target t,String name,String value){
        Deployment d=deployments.get(t.id());if(d==null||!licensed(d.version()))throw new SecurityException("Licence indisponible.");
        var p=manifest(d.version()).parameter(name);String checked=p.validate(value),previous=d.values().get(name);
        d.values().put(name,checked);try{return runtime(t);}catch(RuntimeException e){d.values().put(name,previous);throw e;}
    }
    public synchronized void detachRuntime(Target t){deployments.remove(t.id());runningBlocks.remove(t.id());}
    private Page help(){var r=base("AIDE");r.add(line("M ouvre le Market. /programmarket chat est le mode de secours."));
        r.add(line("1. Catalogue > Details > Acheter > Accepter > Valider ou Rembourser."));
        r.add(line("2. Achats > Installer > Gerer > Configurer > Activer (simulation)."));
        r.add(line("3. Mises a jour : v1.1 incluse, v2.0 payante apres l'achat du diagnostic v1.0."));
        r.add(line("4. Passer en developpeur > Publier > Parametres/extraits > Approuver > Passer en acheteur."));
        r.add(line("Les commandes vendeur sont refusees en role acheteur. Le changement de role reste une simulation du proprietaire solo."));
        r.add(line("Credits, moderation, droits et installation sont simules. Pas d'economie officielle ni execution GS reelle."));
        r.add(line("Etat temporaire de ce monde, remis a zero a la fermeture. Aucune donnee reseau."));
        r.add(row(button("Reinitialiser","reset")));return finish(r);}
    public synchronized Page command(String input){
        String cleaned=input==null?"":input.strip();
        String[] a=cleaned.isEmpty()?new String[]{""}:cleaned.split("\\s+");
        try{
            String verb=a[0].toLowerCase(Locale.ROOT);
            if(SELLER_COMMANDS.contains(verb)&&persona!=Persona.DEVELOPER)throw new SecurityException("commande reservee au developpeur ; changer explicitement de role");
            if(BUYER_COMMANDS.contains(verb)&&persona!=Persona.BUYER)throw new SecurityException("action acheteur : changer explicitement de role");
            return switch(verb){
                case "", "home" -> home();
                case "role" -> {
                    if(a.length!=2||!Set.of("buyer","developer").contains(a[1]))throw new IllegalArgumentException("role buyer ou developer");
                    persona=a[1].equals("buyer")?Persona.BUYER:Persona.DEVELOPER;yield home();
                }
                case "market" -> catalog(page(a));
                case "block" -> blockPage();
                case "deployblock" -> deployBlock(v(a));
                case "blockconfigure" -> blockConfigure();
                case "blockparam" -> {
                    String[] args=cleaned.split("\\s+",3);
                    if(args.length!=3)throw new IllegalArgumentException("parametre et valeur requis");
                    var d=requireDeployment();String value=manifest(d.version()).parameter(args[1]).validate(args[2]);
                    d.values().put(args[1],value);yield blockConfigure();
                }
                case "blockstart" -> {var d=requireDeployment();market.sourceForTrustedRuntime(BUYER,d.version(),offer(d.version()).capabilities());runningBlocks.add(target.id());yield blockPage();}
                case "blockstop" -> {requireDeployment();runningBlocks.remove(target.id());yield blockPage();}
                case "blockremove" -> {var t=requireTarget();runningBlocks.remove(t.id());deployments.remove(t.id());yield blockPage();}
                case "details" -> details(v(a));
                case "trial" -> trial(v(a));
                case "publicinfo" -> publicInfo(v(a),false);
                case "manage" -> manage(v(a));
                case "configure" -> configure(v(a));
                case "setparam" -> {
                    String[] args=cleaned.split("\\s+",6);
                    if(args.length!=6)throw new IllegalArgumentException("setparam ID majeur mineur parametre valeur");
                    yield setParam(v(args),args[4],args[5]);
                }
                case "start" -> activate(v(a),true);
                case "stop" -> activate(v(a),false);
                case "author" -> author(v(a));
                case "authorpreview" -> publicInfo(v(a),true);
                case "paramadd" -> {var k=v(a);manifest(k).add(PublicProgram.Parameter.parse(a));yield author(k);}
                case "paramremove" -> {if(a.length!=5)throw new IllegalArgumentException("parametre manquant");var k=v(a);manifest(k).remove(a[4]);yield author(k);}
                case "excerptadd" -> {if(a.length!=6)throw new IllegalArgumentException("extrait : ID majeur mineur premiere derniere");var k=v(a);manifest(k).addExcerpt(sellerOwnSources.get(k),i(a[4]),i(a[5]));yield author(k);}
                case "excerptclear" -> {var k=v(a);manifest(k).clearExcerpts();yield author(k);}
                case "confirm" -> confirm(v(a));
                case "reserve" -> {if(a.length<5)throw new IllegalArgumentException("ouvre la confirmation avant achat");yield reserve(v(a),a[4]);}
                case "transaction" -> transaction(tx(a));
                case "accept" -> settle(tx(a),true);
                case "refund" -> settle(tx(a),false);
                case "transactions" -> transactions(page(a));
                case "library" -> library(page(a));
                case "install" -> install(v(a));
                case "check" -> check(v(a));
                case "updates" -> updates(page(a));
                case "developer" -> developer(page(a));
                case "publish" -> publish(cleaned.split("\\s+",7));
                case "review" -> {if(a.length<5)throw new IllegalArgumentException("choix moderation manquant");yield review(v(a),a[4]);}
                case "preset" -> preset();
                case "source" -> source(v(a));
                case "reset" -> {
                    if(a.length==2&&a[1].equals("confirm")){reset();yield home();}
                    var r=base("REINITIALISER");r.add(line("Effacer les ventes, licences et publications de CETTE DEMO ?"));
                    r.add(row(button("Confirmer reinitialisation","reset confirm"),text(" "),button("Annuler","home")));yield finish(r);
                }
                default -> help();
            };
        }catch(RuntimeException e){
            var r=base("ACTION REFUSEE");r.add(line(Objects.toString(e.getMessage(),"Action indisponible")));
            r.add(row(button("Retour","home")));return finish(r);
        }
    }
    // Test observations, not part of the chat menu.
    long buyerBalance(){return market.balance(BUYER);}
    long sellerBalance(){return market.balance(SELLER);}
    long held(){return market.escrow();}
    boolean licensed(VersionKey k){Offer o=offer(k);return market.canRun(BUYER,k,o.capabilities());}
    List<Receipt> orders(){return List.copyOf(receipts.values());}
    boolean listed(VersionKey k){return offer(k).approved();}
    boolean installed(VersionKey k){return installed.contains(k);}
    boolean active(VersionKey k){return active.contains(k);}
    String value(VersionKey k,String name){return settings.get(k).get(name);}
}
