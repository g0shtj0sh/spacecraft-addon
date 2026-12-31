import fr.astral.Order;
public class Test {
 public static void main(String[] args){
  assert !Order.firstReceives(true,false,true,9,1,1,2);
  assert Order.firstReceives(false,true,true,1,9,1,2);
  assert !Order.firstReceives(false,false,false,8,2,1,1);
  assert Order.firstReceives(false,false,true,6,2,1,1);
  assert !Order.firstReceives(false,false,true,2,6,1,1);
  assert Order.firstReceives(false,false,true,3,3,0,1);
  for(int reverse=0;reverse<2;reverse++){
   var g=new Order<String>();g.join("piston","A");
   if(reverse==0)g.link("D","B");
   g.link("B","piston");g.link("C","A");
   if(reverse==1)g.link("D","B");
   for(String part:new String[]{"A","B","C","D","piston"})assert g.root(part).equals("A");
   g.link("A","D");assert g.root("D").equals("A");
  }
  var split=new Order<String>();split.link("D","B");
  assert split.root("D").equals("B");assert split.root("A").equals("A");
  System.out.println("20 assertions OK");
 }
}
