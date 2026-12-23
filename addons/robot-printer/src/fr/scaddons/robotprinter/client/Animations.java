package fr.scaddons.robotprinter.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.scaddons.robotprinter.Robot;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Les animations et les points des robots, écrits par la session des modèles (animations.json et robot-points.json, réunis par outils/ressources.py). */
final class Animations {
    /** base + amplitude * sin(2 pi (tours * t / duree + phase)) */
    private record Voie(float base, float amplitude, float tours, float phase) {
        static final Voie NULLE = new Voie(0, 0, 0, 0);

        static Voie de(@Nullable JsonObject o, String nom) {
            if (o == null || !(o.get(nom) instanceof JsonArray a)) return NULLE;
            return new Voie(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat());
        }

        float a(float t) {
            return amplitude == 0 ? base : base + amplitude * (float) Math.sin(2 * Math.PI * (tours * t + phase));
        }
    }

    /** x, y : pixels ; angles : degrés. */
    record Pose(float x, float y, float rx, float ry, float rz, float bras) {
        Pose vers(Pose b, float k) {
            float tour = ((b.ry - ry) % 360 + 540) % 360 - 180;
            return new Pose(x + (b.x - x) * k, y + (b.y - y) * k, rx + (b.rx - rx) * k, ry + tour * k, rz + (b.rz - rz) * k, bras + (b.bras - bras) * k);
        }
    }

    static final class Animation {
        final String visage;
        /** Tours par seconde. */
        final float helice;
        private final float duree;
        private final boolean tourne;
        private final Voie x, y, rx, rz, bras, brasCostaud;

        private Animation(JsonObject o, @Nullable JsonObject costaud) {
            visage = o.get("visage").getAsString();
            helice = o.get("helice").getAsFloat();
            duree = o.get("duree").getAsFloat();
            JsonObject corps = o.getAsJsonObject("corps");
            tourne = corps.get("ry") instanceof JsonElement r && r.isJsonPrimitive();
            x = Voie.de(corps, "x");
            y = Voie.de(corps, "y");
            rx = Voie.de(corps, "rx");
            rz = Voie.de(corps, "rz");
            bras = Voie.de(o.getAsJsonObject("bras"), "rx");
            brasCostaud = costaud == null ? bras : Voie.de(costaud.getAsJsonObject("bras"), "rx");
        }

        Pose pose(Robot.Type type, float secondes) {
            float t = secondes / duree;
            return new Pose(x.a(t), y.a(t), rx.a(t), tourne ? 360 * (t % 1) : 0, rz.a(t), (type == Robot.Type.COSTAUD ? brasCostaud : bras).a(t));
        }
    }

    /** En pixels, dans le repère du robot (bas au milieu : 8, 0, 8). */
    record Points(Vector3f helice, Vector3f bras, Vector3f laser) {
        private static Points de(JsonObject o) {
            return new Points(point(o.getAsJsonArray("helice")), point(o.getAsJsonArray("bras")), point(o.getAsJsonArray("laser")));
        }
    }

    private static final Map<String, Animation> TOUTES = new HashMap<>();
    /** En pixels, dans le repère de la station. */
    static final Vector3f[] SOCLES;
    static final Points BOULON, COSTAUD;

    static {
        JsonObject o;
        try (InputStream f = Animations.class.getResourceAsStream("/assets/sc_robot_printer/robot_printer/animations.json")) {
            o = JsonParser.parseReader(new InputStreamReader(f, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        JsonObject points = o.getAsJsonObject("points"), costaud = o.getAsJsonObject("costaud");
        for (var e : o.getAsJsonObject("animations").entrySet()) TOUTES.put(e.getKey(), new Animation(e.getValue().getAsJsonObject(), costaud.getAsJsonObject(e.getKey())));
        JsonArray socles = points.getAsJsonArray("socles");
        SOCLES = new Vector3f[socles.size()];
        for (int i = 0; i < SOCLES.length; i++) SOCLES[i] = point(socles.get(i).getAsJsonArray());
        BOULON = Points.de(points.getAsJsonObject("boulon"));
        COSTAUD = Points.de(points.getAsJsonObject("costaud"));
    }

    private Animations() {}

    private static Vector3f point(JsonArray a) {
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    static Animation de(String nom) {
        return TOUTES.get(nom);
    }

    static Points points(Robot.Type type) {
        return type == Robot.Type.COSTAUD ? COSTAUD : BOULON;
    }
}
