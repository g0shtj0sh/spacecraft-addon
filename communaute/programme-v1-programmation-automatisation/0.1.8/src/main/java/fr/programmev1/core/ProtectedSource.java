package fr.programmev1.core;
import java.util.*;
import java.util.regex.*;

/** Resolves only explicit parameter calls outside quoted text and comments. */
final class ProtectedSource {
    private static final Pattern CALL=Pattern.compile("param\\s*\\(\\s*\"([a-z][a-z0-9_]{0,23})\"\\s*\\)");
    static String render(String source,PublicProgram manifest,Map<String,String> values){
        StringBuilder out=new StringBuilder();int i=0;
        while(i<source.length()){
            char c=source.charAt(i);
            if(c=='"'||c=='\''){
                int start=i++;while(i<source.length()){char x=source.charAt(i++);if(x=='\\'&&i<source.length())i++;else if(x==c)break;}
                out.append(source,start,i);continue;
            }
            if(c=='#'){
                int end=source.indexOf('\n',i);if(end<0)end=source.length();out.append(source,i,end);i=end;continue;
            }
            if((i==0||!Character.isJavaIdentifierPart(source.charAt(i-1)))&&source.startsWith("param",i)){
                Matcher m=CALL.matcher(source);m.region(i,source.length());
                if(m.lookingAt()){
                    var parameter=manifest.parameter(m.group(1));String raw=parameter.validate(values.getOrDefault(parameter.name(),parameter.initial()));
                    switch(parameter.kind()){
                        case INT,BOOL -> out.append(raw);
                        case TEXT,ENUM -> {
                            // Fail closed on ambiguous GS quoting rather than accepting code fragments.
                            if(raw.indexOf('"')>=0||raw.indexOf('\\')>=0||raw.codePoints().anyMatch(Character::isISOControl))
                                throw new IllegalArgumentException("Texte de paramètre : guillemets, antislash et contrôles interdits.");
                            out.append('"').append(raw).append('"');
                        }
                    }
                    i=m.end();continue;
                }
            }
            out.append(c);i++;
        }
        return out.toString();
    }
}
