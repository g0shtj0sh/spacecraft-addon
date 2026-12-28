package fr.programmev1.core;

import java.util.*;

/** Independent, original diagnostic policies. No world mutation happens here. */
public final class Diagnostics {
    private Diagnostics() {}
    public enum Severity { NORMAL, WARNING, CRITICAL, UNKNOWN }
    public record Position(int x, int y, int z) {
        public long distanceSquared(Position p) {
            long dx = (long)x-p.x, dy = (long)y-p.y, dz = (long)z-p.z;
            return dx*dx+dy*dy+dz*dz;
        }
    }
    public record Damage(Position position, String blockId, double integrityPercent, int crackStage,
                         double criticalPercent, boolean incomplete) {
        public Damage(Position position, String blockId, double integrityPercent, int crackStage) {
            this(position,blockId,integrityPercent,crackStage,50,false);
        }
        public Severity severity() {
            boolean valid=Double.isFinite(integrityPercent)&&integrityPercent>=0&&integrityPercent<=100;
            if (crackStage >= 7 || valid && integrityPercent < criticalPercent) return Severity.CRITICAL;
            if (crackStage >= 0 || valid && integrityPercent < 99.999 || incomplete) return Severity.WARNING;
            return valid ? Severity.NORMAL : Severity.UNKNOWN;
        }
    }
    /** Explicitly distinguish skipped (air/unsupported), unreadable and measured cells. */
    public record Reading(Damage damage, boolean unavailable) {
        public static Reading skip(){return new Reading(null,false);}
        public static Reading unknown(){return new Reading(null,true);}
        public static Reading measured(Damage damage){return new Reading(Objects.requireNonNull(damage),false);}
    }
    public record Report(List<Damage> damages,int measured,int unavailable) {
        public Report {damages=List.copyOf(damages);}
        public long critical(){return damages.stream().filter(d->d.severity()==Severity.CRITICAL).count();}
        public String status(){
            if(measured==0)return unavailable>0?"SCAN INCOMPLET":"AUCUN BLOC MESURABLE";
            String s=critical()>0?"CRITIQUE":damages.isEmpty()?"NORMAL":"ANOMALIES DETECTEES";
            return unavailable>0?s.equals("NORMAL")?"SCAN INCOMPLET":s+" / PARTIEL":s;
        }
    }
    public static Report scanSphere(Position center,int radius,java.util.function.Function<Position,Reading> probe) {
        if(radius<1||radius>8)throw new IllegalArgumentException("radius");
        List<Damage> cells=new ArrayList<>();int measured=0,unavailable=0;
        for(int x=-radius;x<=radius;x++)for(int y=-radius;y<=radius;y++)for(int z=-radius;z<=radius;z++){
            if(x*x+y*y+z*z>radius*radius || x==0&&y==0&&z==0)continue;
            Reading r=probe.apply(new Position(center.x+x,center.y+y,center.z+z));
            if(r.unavailable){unavailable++;continue;}
            if(r.damage==null)continue;
            if(r.damage.severity()==Severity.UNKNOWN){unavailable++;continue;}
            measured++;cells.add(r.damage);
        }
        return new Report(damaged(center,radius,cells),measured,unavailable);
    }
    public static List<Damage> damaged(Position center, int radius, Collection<Damage> cells) {
        if (radius < 1 || radius > 8) throw new IllegalArgumentException("radius");
        return cells.stream().filter(d -> d.position.distanceSquared(center) <= (long)radius*radius)
            .filter(d -> d.severity()==Severity.WARNING || d.severity()==Severity.CRITICAL)
            .sorted(Comparator.comparing(Damage::severity).reversed()
                .thenComparingDouble(d -> Double.isFinite(d.integrityPercent) ? d.integrityPercent : 100)
                .thenComparingLong(d -> d.position.distanceSquared(center))
                .thenComparing(d -> d.position.toString()))
            .toList();
    }
    public static double percent(double integrity, double max) {
        if (!Double.isFinite(integrity) || !Double.isFinite(max) || max <= 0 || integrity < 0 || integrity > max+0.001)
            return Double.NaN;
        return Math.min(100, 100*integrity/max);
    }
}
