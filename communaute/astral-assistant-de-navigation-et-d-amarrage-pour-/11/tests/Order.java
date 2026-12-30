package fr.astral;
import java.util.*;
public final class Order {
    public static final List<String> BASE=List.of("vie","defense","propulsion","utilitaires","industrie","charge");
    public static List<String> parse(String text){
        var items=List.of(text.toLowerCase(Locale.ROOT).trim().split("\\s+"));
        if(items.size()!=BASE.size() || !items.containsAll(BASE)) throw new IllegalArgumentException("Liste invalide");
        return items;
    }
}
