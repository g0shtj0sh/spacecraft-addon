package fr.programmev1.core;

import java.util.*;

/** Versioned public manifest; no arbitrary source access and no concatenation of settings into GS. */
final class PublicProgram {
    enum Kind { INT, BOOL, TEXT, ENUM }
    record Parameter(String name,Kind kind,String initial,int min,int max,List<String> options) {
        Parameter {
            if(name==null||!name.matches("[a-z][a-z0-9_]{0,23}"))throw new IllegalArgumentException("nom du parametre invalide");
            Objects.requireNonNull(kind);Objects.requireNonNull(initial);
            options=List.copyOf(options);
            if(kind==Kind.INT&&(min>max||min< -1_000_000||max>1_000_000))throw new IllegalArgumentException("bornes invalides");
            if(kind==Kind.TEXT&&(max<1||max>64))throw new IllegalArgumentException("longueur 1 a 64");
            if(kind==Kind.ENUM&&(options.isEmpty()||options.size()>8||new HashSet<>(options).size()!=options.size()||options.stream().anyMatch(x->!x.matches("[a-zA-Z0-9_-]{1,24}"))))throw new IllegalArgumentException("choix invalides");
            validateValue(kind,initial,min,max,options);
        }
        String validate(String raw){return validateValue(kind,raw,min,max,options);}
        private static String validateValue(Kind kind,String raw,int min,int max,List<String> options){
            if(raw==null||raw.codePoints().anyMatch(Character::isISOControl))throw new IllegalArgumentException("valeur invalide");
            return switch(kind){
                case INT -> {
                    if(!raw.matches("-?\\d{1,8}"))throw new IllegalArgumentException("entier attendu");
                    int n=Integer.parseInt(raw);
                    if(n<min||n>max)throw new IllegalArgumentException("valeur hors limites : "+min+" a "+max);
                    yield String.valueOf(n);
                }
                case BOOL -> {if(!raw.equals("true")&&!raw.equals("false"))throw new IllegalArgumentException("true ou false attendu");yield raw;}
                case TEXT -> {
                    if(raw.isBlank()||raw.length()>max)throw new IllegalArgumentException("texte de 1 a "+max+" caracteres");
                    yield raw;
                }
                case ENUM -> {if(!options.contains(raw))throw new IllegalArgumentException("choix non autorise");yield raw;}
            };
        }
        String constraints(){return switch(kind){
            case INT->min+".."+max;case BOOL->"true / false";case TEXT->"texte, "+max+" caracteres max";case ENUM->String.join(" / ",options);
        };}
        static Parameter parse(String[] a){
            if(a.length<7)throw new IllegalArgumentException("paramadd ID majeur mineur nom type valeur [options]");
            Kind kind=Kind.valueOf(a[5].toUpperCase(Locale.ROOT));int min=0,max=0;List<String> choices=List.of();
            switch(kind){
                case INT->{if(a.length!=9)throw new IllegalArgumentException("int : valeur min max");min=Integer.parseInt(a[7]);max=Integer.parseInt(a[8]);}
                case BOOL->{if(a.length!=7)throw new IllegalArgumentException("bool : true/false");}
                case TEXT->{if(a.length!=8)throw new IllegalArgumentException("text : valeur longueur_max");max=Integer.parseInt(a[7]);}
                case ENUM->{if(a.length!=8)throw new IllegalArgumentException("enum : valeur choix1,choix2");choices=Arrays.asList(a[7].split(","));}
            }
            return new Parameter(a[4],kind,a[6],min,max,choices);
        }
    }
    record Excerpt(int first,int last,List<String> lines){
        Excerpt{lines=List.copyOf(lines);}
        int chars(){return lines.stream().mapToInt(String::length).sum();}
    }
    private final Map<String,Parameter> parameters=new LinkedHashMap<>();
    private final List<Excerpt> excerpts=new ArrayList<>();
    private boolean sealed;
    boolean sealed(){return sealed;}
    void seal(){sealed=true;}
    private void mutable(){if(sealed)throw new IllegalStateException("fiche publiee immuable : creer une nouvelle version");}
    List<Parameter> parameters(){return List.copyOf(parameters.values());}
    List<Excerpt> excerpts(){return List.copyOf(excerpts);}
    Parameter parameter(String name){
        Parameter p=parameters.get(name);
        if(p==null)throw new SecurityException("parametre non expose par le developpeur");
        return p;
    }
    void add(Parameter p){
        mutable();if(parameters.containsKey(p.name()))throw new IllegalArgumentException("parametre deja defini");
        if(parameters.size()>=8)throw new IllegalStateException("8 parametres maximum");
        parameters.put(p.name(),p);
    }
    void remove(String name){mutable();if(parameters.remove(name)==null)throw new IllegalArgumentException("inconnu");}
    void clearExcerpts(){mutable();excerpts.clear();}
    void addExcerpt(String source,int first,int last){
        mutable();
        String[] lines=source.split("\\R",-1);
        if(first<1||last<first||last>lines.length||last-first+1>5||excerpts.size()>=3)throw new IllegalArgumentException("extrait : 1 a 5 lignes, 3 extraits maxi");
        for(var e:excerpts)if(first<=e.last&&last>=e.first)throw new IllegalArgumentException("extraits superposes");
        List<String> selected=Arrays.asList(lines).subList(first-1,last);
        if(selected.stream().allMatch(String::isBlank))throw new IllegalArgumentException("extrait vide");
        if(selected.stream().anyMatch(s->s.length()>160||s.codePoints().anyMatch(c->Character.isISOControl(c)&&c!='\t')))throw new IllegalArgumentException("ligne trop longue ou caractere de controle");
        Excerpt next=new Excerpt(first,last,selected);
        if(excerpts.stream().mapToInt(Excerpt::chars).sum()+next.chars()>480)throw new IllegalArgumentException("480 caracteres publics maximum");
        boolean hidden=false;
        for(int i=1;i<=lines.length;i++){
            int n=i;
            if(!lines[i-1].isBlank()&&(n<first||n>last)&&excerpts.stream().noneMatch(e->n>=e.first&&n<=e.last)){hidden=true;break;}
        }
        if(!hidden)throw new SecurityException("il faut conserver au moins une ligne de code non publique");
        excerpts.add(next);excerpts.sort(Comparator.comparingInt(Excerpt::first));
    }
    Map<String,String> defaults(){var result=new LinkedHashMap<String,String>();for(Parameter p:parameters.values())result.put(p.name(),p.validate(p.initial()));return result;}
}
