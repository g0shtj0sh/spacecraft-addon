package fr.programmev1;

import java.time.*;
import java.util.function.ToDoubleFunction;
import static fr.programmev1.Reflect.*;

/** Register numeric properties through the existing SpaceCraft registry, not a new parser. */
final class GsProperties {
    private static final String P="com.spacecraft.logic.program.ProgrammableBlockEntity";
    private static final String R="com.spacecraft.logic.PropertyRegistry";
    private static final String D="com.spacecraft.logic.PropertyDef";
    private static final String B="com.spacecraft.content.blockentity.BatteryBlockEntity";
    private static final String SOLAR="com.spacecraft.content.blockentity.SolarPanelBlockEntity";
    private static final String TIMER="com.spacecraft.logic.TimerBlockEntity";
    private static final String REACTOR="com.spacecraft.content.blockentity.power.ReactorBlockEntity";
    private static int added;
    static synchronized int register() {
        if(added>0)return added;
        add("p1_revision", b -> on(b,P,"sourceVersion"));
        add("p1_instructions_last_run",b -> is(b,P)&&num(b,"runs")>0?num(b,"lastSteps"):-1);
        add("p1_launch_mode",b -> is(b,P)?switch (((Enum<?>)call(b,"frequency")).name()) {
            case "NONE" -> 0; case "TICK_1" -> 1; case "TICK_10" -> 10; case "TICK_100" -> 100; default -> -1;
        }:-1);
        add("p1_runs",b->on(b,P,"runs"));
        add("p1_actions_last_run",b->is(b,P)&&num(b,"runs")>0?num(b,"lastActions"):-1);
        add("p1_cost_last_run",b->is(b,P)&&num(b,"runs")>0?num(b,"lastCost"):-1);
        add("p1_delay_s",b->is(b,TIMER)?num(b,"delayTicks")/20.0:-1);
        add("p1_charge_mode",b->is(b,B)?switch(((Enum<?>)call(b,"chargeMode")).name()) {
            case "AUTO" -> 0; case "RECHARGE" -> 1; case "DISCHARGE" -> 2; default -> -1;
        }:-1);
        add("p1_solar_output_mw",b->on(b,SOLAR,"output"));
        add("p1_reactor_fuel_mwh",b->on(b,REACTOR,"fuelMWh"));
        add("p1_power_demand_mw",b->num(report(b),"totalDemand"));
        add("p1_power_generated_mw",b->{Object r=report(b);return num(r,"renewableUsed")+num(r,"fuelUsed");});
        add("p1_grid_block_count",b->num(call(context(b),"grid"),"size"));
        add("p1_epoch_s",b->Instant.now().getEpochSecond());
        add("p1_paris_hour",b->paris().getHour());
        add("p1_paris_minute",b->paris().getMinute());
        add("p1_paris_second",b->paris().getSecond());
        return added;
    }
    private static ZonedDateTime paris(){return ZonedDateTime.now(ZoneId.of("Europe/Paris"));}
    private static double on(Object b,String type,String method){return is(b,type)?num(b,method):-1;}
    private static Object context(Object b){return call(b,"gridContext");}
    private static Object report(Object b){return call(call(call(context(b),"grid"),"power"),"lastReport");}
    private static void add(String id,ToDoubleFunction<Object> reader) {
        ToDoubleFunction<Object> safe=b->{
            try {double n=reader.applyAsDouble(b);return Double.isFinite(n)?n:-1;}
            catch(RuntimeException e){return -1;}
        };
        try {
            stat(R,"registerCommon",stat(D,"number",id,safe)); added++;
        }catch(RuntimeException e) { System.err.println("[programme_v1] GS "+id+" non enregistre: "+e); }
    }
}
