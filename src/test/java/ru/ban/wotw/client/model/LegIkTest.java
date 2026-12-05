package ru.ban.wotw.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.entity.tripod.TripodGeometry;

/**
 * Повторяет прямую кинематику GeckoLib (знаки при загрузке geo.json и порядок
 * Z·Y·X) на настоящей модели и проверяет, что IK ставит лодыжку в цель.
 */
class LegIkTest {
    private static final Path GEO = Path.of(System.getProperty("wotw.projectDir", "."),
            "src/main/resources/assets/wotw/geo/entity/tripod.geo.json");
    private static final float EPS = 1.0e-3f;

    private static final Map<String, Bone> BONES = new HashMap<>();

    private static final class Bone {
        final String parent;
        final Vector3f pivot;
        final Vector3f rot = new Vector3f();

        Bone(String parent, Vector3f pivot, Vector3f rot) {
            this.parent = parent;
            this.pivot = pivot;
            this.rot.set(rot);
        }
    }

    @BeforeAll
    static void loadModel() throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(GEO)).getAsJsonObject();
        JsonArray bones = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
        for (JsonElement e : bones) {
            JsonObject b = e.getAsJsonObject();
            Vector3f pivot = vec(b.getAsJsonArray("pivot"));
            Vector3f rot = b.has("rotation") ? vec(b.getAsJsonArray("rotation")) : new Vector3f();
            // Как BakedModelFactory: X опорной точки и X/Y поворота меняют знак
            Bone bone = new Bone(b.has("parent") ? b.get("parent").getAsString() : null,
                    new Vector3f(-pivot.x, pivot.y, pivot.z).div(16.0f),
                    new Vector3f((float) Math.toRadians(-rot.x), (float) Math.toRadians(-rot.y),
                            (float) Math.toRadians(rot.z)));
            BONES.put(b.get("name").getAsString(), bone);
            INITIAL.put(bone, new Vector3f(bone.rot));
        }
    }

    @Test
    void eulerRoundTrip() {
        Quaternionf q = new Quaternionf().rotateXYZ(0.4f, -0.7f, 1.1f);
        Vector3f e = LegIk.toEulerZyx(q, new Vector3f());
        Quaternionf back = new Quaternionf().rotationZYX(e.z, e.y, e.x);
        assertTrue(Math.abs(Math.abs(q.dot(back)) - 1.0f) < 1.0e-5f, "поворот восстановлен");
    }

    @Test
    void ankleReachesTargetForAllLegs() {
        Vector3f[] offsets = {
                new Vector3f(), new Vector3f(0.6f, 0.0f, 0.0f), new Vector3f(0.0f, 0.8f, -0.9f),
                new Vector3f(-1.0f, -0.4f, 0.5f), new Vector3f(1.2f, 1.5f, 1.2f)};
        for (int leg = 0; leg < TripodGeometry.LEGS; leg++) {
            for (Vector3f offset : offsets) {
                bones().forEach(b -> b.rot.set(initialRot(b)));
                Vector3f restAnkle = world("leg_" + leg + "_foot");
                Vector3f target = new Vector3f(restAnkle).add(offset);
                solve(leg, target);

                Vector3f ankle = world("leg_" + leg + "_foot");
                assertEquals(0.0f, ankle.distance(target), EPS, "лодыжка ноги " + leg + " в цели " + offset);

                Quaternionf footRot = frame("leg_" + leg + "_foot").getNormalizedRotation(new Quaternionf());
                Quaternionf legRot = frame("leg_" + leg).getNormalizedRotation(new Quaternionf());
                assertTrue(Math.abs(Math.abs(footRot.dot(legRot)) - 1.0f) < 1.0e-4f, "стопа остаётся ровной");
            }
        }
    }

    @Test
    void serverHipMatchesModel() {
        for (float yaw : new float[] {0.0f, 37.0f, -120.0f, 200.0f}) {
            for (int leg = 0; leg < TripodGeometry.LEGS; leg++) {
                bones().forEach(b -> b.rot.set(initialRot(b)));
                Vector3f hip = world("leg_" + leg + "_hip");
                Vec3 world = TripodGeometry.modelToWorld(hip.x, hip.y, hip.z, yaw).scale(TripodGeometry.MODEL_SCALE);
                Vec3 expected = TripodGeometry.hip(Vec3.ZERO, leg, yaw);
                assertEquals(0.0, world.distanceTo(expected), 1.0e-3, "бедро " + leg + " при yaw " + yaw);
            }
        }
    }

    @Test
    void kneeStaysOutwardWhenFootIsBehindHip() {
        for (int leg = 0; leg < TripodGeometry.LEGS; leg++) {
            bones().forEach(b -> b.rot.set(initialRot(b)));
            Vector3f hip = world("leg_" + leg + "_hip");
            Vector3f restAnkle = world("leg_" + leg + "_foot");
            Vector3f outward = new Vector3f(restAnkle.x - hip.x, 0.0f, restAnkle.z - hip.z).normalize();
            Vector3f target = new Vector3f(hip.x, restAnkle.y + 0.5f, hip.z).fma(-0.8f, outward);
            solve(leg, target);

            Vector3f knee = world("leg_" + leg + "_knee");
            float kneeOut = new Vector3f(knee).sub(hip).dot(outward);
            assertTrue(kneeOut > 0.0f, "колено ноги " + leg + " осталось снаружи: " + kneeOut);
            assertEquals(0.0f, world("leg_" + leg + "_foot").distance(target), EPS, "лодыжка в цели");
        }
    }

    @Test
    void serverRestFootMatchesModel() {
        float yaw = 63.0f;
        for (int leg = 0; leg < TripodGeometry.LEGS; leg++) {
            bones().forEach(b -> b.rot.set(initialRot(b)));
            Vector3f ankle = world("leg_" + leg + "_foot");
            Vec3 world = TripodGeometry.modelToWorld(ankle.x, ankle.y, ankle.z, yaw).scale(TripodGeometry.MODEL_SCALE);
            Vec3 expected = TripodGeometry.restFoot(Vec3.ZERO, leg, yaw).add(0.0, TripodGeometry.ANKLE, 0.0);
            assertEquals(0.0, world.distanceTo(expected), 1.0e-3, "стопа " + leg + " в покое");
        }
    }

    @Test
    void serverModelPointsMatchModel() {
        bones().forEach(b -> b.rot.set(initialRot(b)));
        for (var entry : TripodGeometry.MODEL_POINTS.entrySet()) {
            Vector3f bone = world(entry.getKey());
            Vector3f px = new Vector3f(bone).mul(16.0f);
            assertEquals(0.0f, px.distance((float) entry.getValue().x, (float) entry.getValue().y,
                    (float) entry.getValue().z), 0.05f, "точка " + entry.getKey() + " в модели: " + px);
        }
    }

    @Test
    void tentacleReachesTarget() {
        bones().forEach(b -> b.rot.set(initialRot(b)));
        for (int t = 0; t < 6; t++) {
            Vector3f[] pivots = new Vector3f[8];
            for (int s = 0; s < 8; s++) {
                pivots[s] = BONES.get("tentacle_" + t + "_seg_" + s).pivot;
            }
            Matrix4f rootFrame = frame("tentacle_" + t);
            Vector3f endLocal = new Vector3f(pivots[0]).sub(0.0f, 4.0f, 0.0f);
            Vector3f root = world("tentacle_" + t);
            for (Vector3f offset : new Vector3f[] {new Vector3f(1.5f, -1.5f, 0.0f), new Vector3f(-1.0f, -2.0f, 1.0f),
                    new Vector3f(0.5f, -2.6f, -0.8f), new Vector3f(2.0f, -0.5f, 1.0f)}) {
                Vector3f target = new Vector3f(root).add(offset);
                Quaternionf[] rot = TentacleIk.solve(rootFrame, pivots, endLocal, target);
                float miss = TentacleIk.end(rootFrame, pivots, endLocal, rot).distance(target);
                assertTrue(miss < 0.05f, "щупальце " + t + " к " + offset + ": промах " + miss);
            }
        }
    }

    private static void solve(int leg, Vector3f target) {
        Matrix4f legFrame = frame("leg_" + leg);
        Vector3f hipRot = new Vector3f();
        Vector3f kneeRot = new Vector3f();
        Vector3f footRot = new Vector3f();
        LegIk.solve(legFrame, BONES.get("leg_" + leg + "_hip").pivot, BONES.get("leg_" + leg + "_knee").pivot,
                BONES.get("leg_" + leg + "_foot").pivot, target, hipRot, kneeRot, footRot);
        BONES.get("leg_" + leg + "_hip").rot.set(hipRot);
        BONES.get("leg_" + leg + "_knee").rot.set(kneeRot);
        BONES.get("leg_" + leg + "_foot").rot.set(footRot);
    }

    private static Vector3f world(String bone) {
        return point(bone, BONES.get(bone).pivot);
    }

    private static Vector3f point(String bone, Vector3f p) {
        String parent = BONES.get(bone).parent;
        Matrix4f m = parent == null ? new Matrix4f() : frame(parent);
        return m.transformPosition(p, new Vector3f());
    }

    private static Matrix4f frame(String name) {
        Bone b = BONES.get(name);
        Matrix4f parent = b.parent == null ? new Matrix4f() : frame(b.parent);
        return parent.translate(b.pivot).rotateZ(b.rot.z).rotateY(b.rot.y).rotateX(b.rot.x)
                .translate(-b.pivot.x, -b.pivot.y, -b.pivot.z);
    }

    private static Iterable<Bone> bones() {
        return BONES.values();
    }

    private static final Map<Bone, Vector3f> INITIAL = new HashMap<>();

    private static Vector3f initialRot(Bone b) {
        return INITIAL.computeIfAbsent(b, k -> new Vector3f(k.rot));
    }

    private static Vector3f vec(JsonArray a) {
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }
}
