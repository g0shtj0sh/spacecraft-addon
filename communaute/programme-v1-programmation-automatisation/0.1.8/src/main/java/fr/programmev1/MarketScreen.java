package fr.programmev1;

import fr.programmev1.core.SoloMarket;
import fr.programmev1.core.ScriptStore;
import java.util.*;
import static fr.programmev1.Reflect.*;

/** Native marketplace: a navigable catalog, library, transactions and developer views. */
final class MarketScreen extends PanelScreen {
    private static final int MARKET_BG=0xff16242d, MARKET_EDGE=0xff415d68, MARKET_CARD=0xff20343e,
        MARKET_HEADER=0xff101c24, MARKET_TEAL=0xff77dbce, MARKET_GOLD=0xffffc274, MARKET_MUTED=0xffa6bec8;
    private static final String[] NAV={"Acheter","Vendre","Mes scripts","Mises à jour"};
    private static final String[] TABS={"shop","sell","personal","simpleupdates"};
    private static final String[] BLOCK_NAV={"Achetés","Mes scripts"};
    private static final String[] BLOCK_TABS={"ctxblock","personal"};
    private final Object server,pos; private final UUID uuid; private final String draft;
    private final boolean contextual;
    private ScriptStore store; private String tab="shop",notice="",prompt,commandPrefix="";
    private SoloMarket.Page page;
    private boolean pending; private int scroll,maxScroll;
    private Object editor; private String editorValue="",copyToSave="";
    private String sellingName="",sellingSource="";private long sellingPrice;
    private List<String> scriptNames=List.of();
    private record Content(String text,List<SoloMarket.Segment> actions,int height,boolean card){}
    private static boolean product(Content c){return c.height==35&&c.card&&c.actions.size()==1&&c.text.contains("   |   ");}
    @Override int buttonBackground(Button b,boolean hovered){
        return b.selected()?0xff285751:hovered?0xff416471:0xff25414b;
    }
    @Override int buttonBorder(Button b){return b.selected()?MARKET_TEAL:MARKET_EDGE;}
    MarketScreen(Object client,Object server,UUID uuid,Object pos,String draft){
        super(client,draft==null?"Market de scripts":"Scripts du bloc");this.server=server;this.uuid=uuid;this.pos=pos;this.draft=draft;contextual=draft!=null;
        if(contextual)tab=pos==null?"personal":"ctxblock";
        try{store=new ScriptStore(MarketClient.scriptsPath(client));}
        catch(Exception e){notice="Bibliothèque locale indisponible : "+e.getMessage();MarketClient.report("Bibliothèque",e);}
    }
    @Override protected void init(){
        super.init();if(page==null&&!pending)navigate(tab);
    }
    private void navigate(String next){
        if(pending)return;
        tab=next;scroll=0;prompt=null;editor=null;notice="";
        if(tab.equals("personal")||tab.equals("sell")){personal();return;}
        request(tab);
    }
    private void request(String action){
        if(closed||pending||failed)return;
        if(action.equals("shop"))tab="shop";
        if(action.equals("simpleupdates")||action.startsWith("simpleupdate "))tab="simpleupdates";
        if(action.equals("ctxblock")||action.startsWith("ctxinstall")||action.equals("ctxremove"))tab="ctxblock";
        dispatch(()->contextual?SoloMarketCommands.blockAction(server,uuid,pos,action):SoloMarketCommands.marketPortal(server,uuid,action));
    }
    private void dispatch(java.util.function.Supplier<SoloMarket.Page> action){
        if(closed||pending||failed)return;pending=true;scroll=0;prompt=null;editor=null;
        try{
            call(server,"execute",(Runnable)()->{
                SoloMarket.Page result;
                try{result=action.get();}
                catch(RuntimeException ex){MarketClient.report("Service Market",ex);result=localPage("ACTION REFUSÉE",List.of(row(text("Action impossible dans ce monde solo."))));}
                SoloMarket.Page received=result;
                try{call(client,"execute",(Runnable)()->{if(closed||failed)return;pending=false;page=received;redraw();});}
                catch(RuntimeException ex){MarketClient.report("Retour Market",ex);}
            });redraw();
        }catch(RuntimeException|LinkageError failure){error(failure);}
    }
    private static SoloMarket.Segment text(String s){return new SoloMarket.Segment(s,null,false);}
    private static SoloMarket.Segment action(String label,String cmd){return new SoloMarket.Segment(label,cmd,false);}
    private static SoloMarket.Row row(SoloMarket.Segment... s){return new SoloMarket.Row(List.of(s));}
    private static SoloMarket.Page localPage(String title,List<SoloMarket.Row> r){
        var rows=new ArrayList<SoloMarket.Row>();rows.add(row(text(title)));rows.add(row(text("Bibliothèque personnelle · locale")));rows.addAll(r);
        return new SoloMarket.Page(rows);
    }
    private void personal(){
        var rows=new ArrayList<SoloMarket.Row>();
        boolean sell=tab.equals("sell");
        if(sell)rows.add(row(text("Choisis un script enregistré pour le vendre ou publier une nouvelle version.")));
        else {
            if(draft!=null&&!draft.isBlank()&&!draft.startsWith("echo(\"Programme_v1 protege : ")){
                rows.add(row(text("Code du bloc · "+draft.lines().count()+" lignes"),action("Enregistrer","local:save")));
            }
            rows.add(row(action("Importer le presse-papiers","local:import")));
        }
        if(store==null)rows.add(row(text("Dossier de scripts indisponible.")));
        else{
            var values=store.all();scriptNames=List.copyOf(values.keySet());
            if(values.isEmpty())rows.add(row(text("Aucun script enregistré. Dans Mes scripts, importe ou enregistre un code.")));
            for(int i=0;i<scriptNames.size();i++){
                String name=scriptNames.get(i);var caption=text(name+"  |  "+values.get(name).lines().count()+" lignes");
                rows.add(sell?row(caption,action("Vendre","local:sell "+i)):
                    row(caption,action("Ouvrir","local:view "+i),action("Copier","local:copy "+i),action("Modifier","local:replaceask "+i),action("Supprimer","local:confirm "+i)));
            }
        }
        page=localPage(sell?"VENDRE":"MES SCRIPTS",rows);redraw();
    }
    private void ask(String title,String prefix,String initial){
        prompt=title;commandPrefix=prefix;editorValue=initial;editor=null;redraw();
    }
    private void local(String command){
        try{
            if(command.equals("local:back")){scroll=0;personal();return;}
            if(command.equals("local:save")||command.equals("local:import")){
                if(store==null)return;copyToSave=command.equals("local:save")?draft:MarketClient.clipboard(client);
                if(copyToSave==null||copyToSave.isBlank())throw new IllegalArgumentException("Aucun code à enregistrer.");
                ask("Nom du script","local:save ","Mon script");return;
            }
            if(command.startsWith("local:save ")){
                if(store==null)return;store.add(command.substring(11),copyToSave);
                notice="Script enregistré.";prompt=null;editor=null;scroll=0;personal();return;
            }
            if(command.startsWith("local:price ")){
                sellingPrice=Long.parseLong(command.substring(12).strip());
                if(sellingPrice<0||sellingPrice>1000000)throw new IllegalArgumentException("Prix entre 0 et 1 000 000 CC.");
                ask("Version (ex. 1.0 ou 2.0)","local:version ","1.0");return;
            }
            if(command.startsWith("local:version ")){
                String v=command.substring(14).strip();
                if(!v.matches("[0-9]{1,4}\\.[0-9]{1,4}"))throw new IllegalArgumentException("Format de version : 1.0");
                String id=java.text.Normalizer.normalize(sellingName,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","_").replaceAll("^_+|_+$","");
                if(id.length()>32)id=id.substring(0,32);if(id.isEmpty())throw new IllegalArgumentException("Nom de script invalide.");
                final String listing=id,src=sellingSource;final long price=sellingPrice;
                String[] parts=v.split("\\.");int major=Integer.parseInt(parts[0]),minor=Integer.parseInt(parts[1]);
                dispatch(()->SoloMarketCommands.publish(server,uuid,listing,major,minor,price,src));return;
            }
            String[] parts=command.split(" ",2);if(parts.length!=2||store==null)return;
            int index=Integer.parseInt(parts[1]);String name=scriptNames.get(index),source=store.all().get(name);
            switch(parts[0]){
                case "local:sell"->{sellingName=name;sellingSource=source;ask("Prix de vente en CC","local:price ","100");}
                case "local:replaceask"->{
                    copyToSave=MarketClient.clipboard(client);
                    if(copyToSave==null||copyToSave.isBlank())throw new IllegalArgumentException("Copie d'abord le nouveau code.");
                    page=localPage("MODIFIER "+name,List.of(row(text("Remplacer la copie personnelle par le code du presse-papiers ? Les versions vendues restent inchangées.")),row(action("Confirmer","local:replace "+index),action("Annuler","local:back"))));scroll=0;redraw();
                }
                case "local:replace"->{store.replace(name,copyToSave);notice="Script personnel mis à jour.";scroll=0;personal();}
                case "local:copy"->{MarketClient.clipboard(client,source);notice="Copié. Colle dans l'éditeur SpaceCraft.";redraw();}
                case "local:view"->{
                    List<SoloMarket.Row> rows=new ArrayList<>();rows.add(row(action("Retour","local:back"),action("Copier","local:copy "+index)));
                    for(String line:source.split("\\R",-1))rows.add(row(text(line.isEmpty()?" ":line)));
                    page=localPage(name,rows);scroll=0;redraw();
                }
                case "local:confirm"->{page=localPage("SUPPRIMER "+name,List.of(row(text("Supprimer uniquement cette copie personnelle ?")),row(action("Confirmer","local:delete "+index),action("Annuler","local:back"))));scroll=0;redraw();}
                case "local:delete"->{store.remove(name);notice="Copie supprimée.";scroll=0;personal();}
                default->{}
            }
        }catch(Exception e){notice=Objects.toString(e.getMessage(),"Action impossible.");redraw();}
    }
    private void execute(SoloMarket.Segment segment){
        if(pending)return;
        String cmd=segment.command().replaceFirst("^/programmarket\\s*","");
        if(cmd.startsWith("local:")){local(cmd);return;}
        if(segment.suggest()){
            prompt="Modifier la valeur";commandPrefix="";
            String[] a=cmd.split("\\s+",cmd.startsWith("setparam ")?6:3);
            if(cmd.startsWith("setparam ")&&a.length==6){commandPrefix=String.join(" ",Arrays.copyOf(a,5))+" ";editorValue=a[5];}
            else {prompt="Éditer la proposition";editorValue=cmd;}
            editor=null;redraw();
        }else request(cmd);
    }
    private static String rowText(SoloMarket.Row r){StringBuilder b=new StringBuilder();for(var s:r.parts())if(s.command()==null)b.append(s.text());return b.toString().strip();}
    private static boolean footerNav(SoloMarket.Row row){
        Set<String> nav=Set.of("market","library","updates","transactions","help","developer","role buyer","role developer");
        var commands=row.parts().stream().filter(s->s.command()!=null).map(s->s.command().replaceFirst("^/programmarket\\s*","")).toList();
        return commands.size()>=3&&commands.stream().allMatch(nav::contains)&&commands.stream().anyMatch(x->x.startsWith("role ")||x.equals("market"));
    }
    private static String actionName(SoloMarket.Segment segment){String s=segment.text();return s.startsWith("[")&&s.endsWith("]")?s.substring(1,s.length()-1):s;}
    @Override void layout(){
        if(editor!=null)editorValue=(String)call(editor,"getValue");
        editor=null;
        int pw=Math.min(width-8,456),ph=Math.min(height-8,288),px=(width-pw)/2,py=(height-ph)/2;
        rect(px,py,pw,ph,MARKET_EDGE);rect(px+1,py+1,pw-2,ph-2,MARKET_BG);
        rect(px+3,py+3,pw-6,25,MARKET_HEADER);
        rect(px+3,py+27,pw-6,1,MARKET_TEAL);
        label(contextual?"SCRIPTS DU BLOC":"MARKET DE SCRIPTS",px+11,py+12,MARKET_TEAL);
        if(!contextual&&pw>=345)label("SOLO / DÉMO",px+pw-106,py+12,MARKET_MUTED);
        button("×",px+pw-28,py+7,20,19,MARKET_MUTED,false,this::onClose);
        String[] nav=contextual?BLOCK_NAV:NAV,tabs=contextual?BLOCK_TABS:TABS;
        int x=px+8,top=py+52,w=pw-16,bt=py+ph;
        int navW=(w-(nav.length-1)*3)/nav.length;
        for(int i=0;i<nav.length;i++){
            int index=i;
            button(nav[i],x+i*(navW+3),py+31,navW,18,tab.equals(tabs[i])?MARKET_TEAL:MARKET_MUTED,tab.equals(tabs[i]),()->navigate(tabs[index]));
        }
        if(page==null){label("Chargement…",x,top+9,MUTED);return;}
        List<SoloMarket.Row> rows=page.rows();
        String heading=rows.isEmpty()?"MARKET":rowText(rows.get(0)).replace("====","").replace("PROGRAMME_V1 | ","").replace(" | ACHETEUR","").replace(" | DEVELOPPEUR","").strip();
        label(fit(heading,w-5),x,top+1,TEXT);
        String subtitle=rows.size()>1?rowText(rows.get(1)).replace("SOLO DEMO | ",""):"";
        rect(x,top+12,w,14,MARKET_HEADER);
        String[] balances=subtitle.split("  \\|  ",2);
        label(fit(balances[0],w-10),x+5,top+15,MARKET_GOLD);
        if(balances.length==2&&measure(balances[0])+measure(balances[1])+23<=w)
            label(balances[1],x+w-measure(balances[1])-5,top+15,MARKET_MUTED);
        int start=top+28, bottom=bt-25-(prompt!=null?32:0)-(notice.isEmpty()?0:14);
        if(bottom<start+23){
            label("Réduis l'échelle de l'interface Minecraft.",x,top+36,WARN);
            if(prompt!=null){button("Annuler",x,bt-21,75,17,()->{prompt=null;editor=null;redraw();});}
            return;
        }
        List<Content> cards=new ArrayList<>();
        for(int i=2;i<rows.size();i++){
            var r=rows.get(i);if(footerNav(r))continue;
            String value=rowText(r);var a=r.parts().stream().filter(s->s.command()!=null).toList();
            var lines=value.isBlank()?List.<String>of():wrap(value,w-16);
            boolean card=!a.isEmpty()&&!lines.isEmpty();
            if((heading.equals("ACHETER")||heading.equals("MISES À JOUR"))&&a.size()==1&&value.contains("   |   ")&&bottom-start>=35){
                cards.add(new Content(value,a,35,true));continue;
            }
            if(a.size()==1&&lines.size()==1&&measure(value)+Math.max(58,measure(actionName(a.get(0)))+16)+22<=w){
                cards.add(new Content(value,a,25,true));continue;
            }
            int groupCount=0,used=0;
            for(var segment:a){int need=Math.min(w-12,Math.max(50,measure(actionName(segment))+16));if(used>0&&used+need+4>w-12){groupCount++;used=0;}used+=need+4;}
            if(!a.isEmpty())groupCount++;
            int h=Math.max(12,lines.size()*11+groupCount*21+((card||!a.isEmpty())?10:4));
            if(h>bottom-start){
                for(String l:lines)cards.add(new Content(l,List.of(),13,false));
                // No action is lost at a narrow GUI scale; one control per continuation.
                for(var segment:a)cards.add(new Content("",List.of(segment),23,false));
            }else cards.add(new Content(value,a,h,card));
        }
        int last=cards.size(),lastHeight=0;
        while(last>0&&lastHeight+cards.get(last-1).height<=bottom-start){lastHeight+=cards.get(--last).height;}
        maxScroll=cards.isEmpty()?0:Math.min(cards.size()-1,last);scroll=Math.min(scroll,maxScroll);
        int y=start,i=scroll;
        for(;i<cards.size();i++){
            Content c=cards.get(i);if(y+c.height>bottom&&i>scroll)break;
            if(y>=bottom)break;
            if(c.card||!c.actions.isEmpty()){rect(x,y,w,Math.min(c.height,bottom-y)-3,MARKET_CARD);rect(x,y,2,Math.min(c.height,bottom-y)-3,MARKET_EDGE);}
            if(product(c)){
                String[] fields=c.text.split("   \\|   ",2);
                var a=c.actions.get(0);int bw=Math.min(w/2,Math.max(66,measure(actionName(a))+16));
                // Program title, price/license and one action, not an editable parameter form.
                label(fit(fields[0],w-bw-25),x+9,y+6,TEXT);
                label(fit(fields[1],w-bw-22),x+9,y+18,fields[1].equals("ACHETÉ")||fields[1].equals("INCLUSE")?MARKET_TEAL:MARKET_GOLD);
                button(actionName(a),x+w-bw-7,y+6,bw,20,MARKET_TEAL,false,()->execute(a));y+=c.height;continue;
            }
            if(c.height==25&&c.card&&c.actions.size()==1){
                var action=c.actions.get(0);int bw=Math.max(58,measure(actionName(action))+16);
                label(fit(c.text,w-bw-20),x+6,y+7,TEXT);button(actionName(action),x+w-bw-5,y+3,bw,18,MARKET_TEAL,false,()->execute(action));y+=c.height;continue;
            }
            int yy=y+3;
            if(!c.text.isBlank())for(String line:wrap(c.text,w-16)){
                if(yy+10>bottom)break;label(line,x+7,yy,c.card?TEXT:MUTED);yy+=11;
            }
            int cx=x+6,avail=w-12;
            for(var a:c.actions){
                int bw=Math.min(avail,Math.max(50,measure(actionName(a))+16));
                if(cx+bw>x+w-6){cx=x+6;yy+=21;}
                if(yy+18>bottom)break;
                button(actionName(a),cx,yy,bw,18,MARKET_TEAL,false,()->execute(a));cx+=bw+4;
            }
            y+=c.height;
        }
        int fy=bt-21;
        if(scroll>0)button("▲",x,fy,24,17,()->{scroll--;redraw();});
        label((cards.isEmpty()?0:scroll+1)+" / "+cards.size(),x+30,fy+4,MUTED);
        if(scroll<maxScroll)button("▼",x+88,fy,24,17,()->{scroll=Math.min(maxScroll,scroll+1);redraw();});
        if(pending)label("Chargement…",x+118,fy+4,ACCENT);

        if(!notice.isEmpty())label(fit(notice,w),x,fy-(prompt!=null?42:14),WARN);
        if(prompt!=null){
            label(prompt,x,fy-33,ACCENT);
            editor=edit(x,fy-22,w-66,18,editorValue,prompt,8192);
            button("OK",x+w-62,fy-22,28,18,()->{
                String value=(String)call(editor,"getValue");String cmd=commandPrefix+value;prompt=null;editor=null;
                if(cmd.startsWith("local:"))local(cmd);else request(cmd);
            });
            button("×",x+w-30,fy-22,28,18,MUTED,false,()->{prompt=null;editor=null;redraw();});
        }
    }
    @Override public boolean mouseScrolled(double x,double y,double sx,double sy){
        if(sy==0)return false;scroll=Math.max(0,Math.min(maxScroll,scroll+(sy<0?1:-1)));redraw();return true;
    }
}
