package fr.astral;
import java.util.*;
public final class Order<T>{
 private final Map<T,T> group=new HashMap<>();
 private final Map<T,T> parent=new HashMap<>();
 public T unit(T x){while(group.containsKey(x))x=group.get(x);return x;}
 public void join(T a,T b){a=unit(a);b=unit(b);if(!a.equals(b))group.put(a,b);}
 public T root(T x){
   x=unit(x);
   while(parent.containsKey(x)) x=parent.get(x);
   return x;
 }
 public void link(T child,T receiver){
   T a=root(child), b=root(receiver);
   if(!a.equals(b))parent.put(a,b);
 }
 public static boolean firstReceives(boolean fromA,boolean fromB,boolean auto,double yA,double yB,double speedA,double speedB){
   if(fromA!=fromB)return fromB;
   if(!auto)return false;
   if(Math.abs(yA-yB)>.1)return yA>yB;
   return speedA<speedB;
 }
}
