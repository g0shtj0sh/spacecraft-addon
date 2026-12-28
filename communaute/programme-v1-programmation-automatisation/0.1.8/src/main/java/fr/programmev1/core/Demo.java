package fr.programmev1.core;

import java.util.*;
import static fr.programmev1.core.Diagnostics.*;

public final class Demo {
    public static void main(String[] args) {
        System.out.println("programme_v1 — DEMONSTRATION HORS JEU (credits fictifs)");
        var origin=new Position(0,0,0);
        damaged(origin,5,List.of(new Damage(new Position(1,0,0),"cargo_demo",95,-1),
            new Damage(new Position(2,0,0),"coque_demo",24,-1),
            new Damage(new Position(9,0,0),"hors_zone",20,-1))).forEach(System.out::println);
        Market m=new Market();UUID dev=UUID.randomUUID(),client=UUID.randomUUID();
        Market.VersionKey v1=new Market.VersionKey("diagnostic",1,0), patch=new Market.VersionKey("diagnostic",1,1),v2=new Market.VersionKey("diagnostic",2,0);
        Set<String> caps=Set.of("READ_DIAGNOSTICS");m.grantDemoCredits(client,1000);
        m.publish(dev,v1,200,"echo(\"Diagnostic\")",caps);m.review(v1,true);
        m.publish(dev,patch,200,"echo(\"Diagnostic 1.1\")",caps);m.review(patch,true);
        m.publish(dev,v2,300,"echo(\"Diagnostic 2.0\")",caps);m.review(v2,true);
        UUID tx=UUID.randomUUID();
        System.out.println("Catalogue (source privee) : "+m.catalog());
        m.reserve(client,v1,caps,tx);System.out.println("Sequestre : "+m.escrow());
        m.settle(client,tx,true);System.out.println("Achat V1 : client "+m.balance(client)+", developpeur "+m.balance(dev));
        System.out.println("Version 1.1 incluse : "+m.canRun(client,patch,caps));
        System.out.println("Version 2 payante : "+!m.canRun(client,v2,caps));
        System.out.println("Somme des credits conservee : "+(m.accountedCredits()==m.totalDemoCredits()));
    }
}
