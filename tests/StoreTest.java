import java.util.*;
public class StoreTest {
 static int passed;
 static void check(boolean b,String label){if(!b)throw new AssertionError(label);System.out.println("PASS "+label);passed++;}
 static void rejects(Runnable r,String label){try{r.run();throw new AssertionError(label);}catch(Main.Bad expected){check(true,label);}}
 public static void main(String[] args){var s=new Main.Memory();check(s.products().size()==8,"catalogue");var o=s.create(Map.of("p01",2,"p03",1));check(o.total()==997,"server calculates total");check(s.products().get(0).stock()==22,"stock reserved");rejects(()->s.create(Map.of("p01",11)),"quantity cap");rejects(()->s.create(Map.of("unknown",1)),"unknown product");rejects(()->s.status(o.id(),"Collected"),"invalid transition");s.status(o.id(),"Accepted");s.status(o.id(),"Ready");s.status(o.id(),"Collected");check(s.orders().get(0).status().equals("Collected"),"order lifecycle");var d=s.create(Map.of("p01",1));s.status(d.id(),"Declined");check(s.products().get(0).stock()==22,"decline restores stock");rejects(()->s.status(d.id(),"Declined"),"no double restock");System.out.println(passed+" checks passed");}
}
