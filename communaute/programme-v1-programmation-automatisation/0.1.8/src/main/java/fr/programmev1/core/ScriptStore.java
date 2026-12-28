package fr.programmev1.core;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Only user-created script snapshots, never purchased private sources. */
public final class ScriptStore {
    private final Path file;
    private final TreeMap<String,String> scripts=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    public ScriptStore(Path file) throws IOException {
        this.file=file;
        if(Files.exists(file)){
            if(Files.size(file)>8_000_000)throw new IOException("Bibliotheque trop volumineuse");
            Properties p=new Properties();try(var in=Files.newInputStream(file)){p.load(in);}
            for(String name:p.stringPropertyNames())if(validName(name)&&p.getProperty(name).length()<=32000)scripts.put(name,p.getProperty(name));
        }
    }
    private static boolean validName(String s){return s!=null&&!s.isBlank()&&s.length()<=48&&!s.chars().anyMatch(Character::isISOControl);}
    public Map<String,String> all(){return Collections.unmodifiableMap(new TreeMap<>(scripts));}
    public void add(String name,String source) throws IOException {
        name=name.strip();if(!validName(name))throw new IllegalArgumentException("Nom : 1 a 48 caracteres.");
        if(source==null||source.isBlank()||source.length()>32000)throw new IllegalArgumentException("Script vide ou trop long.");
        if(scripts.containsKey(name))throw new IllegalArgumentException("Ce nom existe deja.");
        if(scripts.size()>=100)throw new IllegalArgumentException("Limite de 100 scripts personnels.");
        scripts.put(name,source);try{save();}catch(IOException e){scripts.remove(name);throw e;}
    }
    public void replace(String name,String source) throws IOException {
        if(!scripts.containsKey(name)||source==null||source.isBlank()||source.length()>32000)throw new IllegalArgumentException("Script absent, vide ou trop long.");
        String old=scripts.put(name,source);try{save();}catch(IOException e){scripts.put(name,old);throw e;}
    }
    public void remove(String name) throws IOException{
        String old=scripts.remove(name);if(old==null)return;
        try{save();}catch(IOException e){scripts.put(name,old);throw e;}
    }
    private void save() throws IOException{
        Files.createDirectories(file.getParent());Path tmp=Files.createTempFile(file.getParent(),"scripts-",".tmp");
        try{
            Properties p=new Properties();p.putAll(scripts);
            try(var out=Files.newOutputStream(tmp)){p.store(out,"Programme V1 - personal scripts");}
            try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(tmp);}
    }
}
