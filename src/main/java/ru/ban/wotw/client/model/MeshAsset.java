package ru.ban.wotw.client.model;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import ru.ban.wotw.WotwMod;

/**
 * Гладкие сетки из tools/model: квады по частям, вершины в блоках модели,
 * UV — доли атласа. Загружаются при первом рендере и сбрасываются при перезагрузке ресурсов.
 */
public final class MeshAsset {
    public static final MeshAsset TRIPOD = new MeshAsset("mesh/tripod.json");
    public static final MeshAsset FIELD_GUN = new MeshAsset("mesh/field_gun.json");
    public static final MeshAsset CYLINDER = new MeshAsset("mesh/cylinder.json");
    public static final MeshAsset MARTIAN = new MeshAsset("mesh/martian.json");
    /** Облегчённый марсианин для дальних: в ~5 раз меньше квадов, та же текстура и части. */
    public static final MeshAsset MARTIAN_LOD = new MeshAsset("mesh/martian_lod.json");
    public static final MeshAsset PROBE = new MeshAsset("mesh/probe.json");
    public static final ResourceManagerReloadListener RELOAD = manager -> {
        TRIPOD.parts = null;
        FIELD_GUN.parts = null;
        CYLINDER.parts = null;
        MARTIAN.parts = null;
        MARTIAN_LOD.parts = null;
        PROBE.parts = null;
    };

    private static final Vector3f POSITION = new Vector3f();
    private static final Vector3f NORMAL = new Vector3f();

    private final ResourceLocation location;
    private Map<String, Part> parts;
    private Map<String, float[]> extras;

    /**
     * Вершины по четыре на квад: позиции xyz, нормали xyz, UV; shades — запечённое затенение или null;
     * attrs — свои атрибуты вершин генератора (по attrsPerVertex на вершину) или null.
     */
    public record Part(float[] positions, float[] normals, float[] uvs, float[] shades, float[] attrs) {
        public int vertexCount() {
            return positions.length / 3;
        }

        public int attrsPerVertex() {
            return attrs == null ? 0 : attrs.length / vertexCount();
        }
    }

    /** Смещает вершину i в пространстве сетки перед позой. */
    @FunctionalInterface
    public interface Deformer {
        void apply(int vertex, Vector3f position);
    }

    private MeshAsset(String path) {
        this.location = ResourceLocation.fromNamespaceAndPath(WotwMod.MODID, path);
    }

    public Part part(String name) {
        if (parts == null) {
            load();
        }
        return parts.get(name);
    }

    /** Именованные числа генератора (шарниры, корни), null — нет такого. */
    public float[] extra(String name) {
        if (parts == null) {
            load();
        }
        return extras.get(name);
    }

    /** Рисует часть в текущей позе (только с потока рендера). */
    public static void draw(PoseStack poseStack, Part part, VertexConsumer buffer, int light, int overlay,
                            int colour) {
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();
        float[] p = part.positions();
        float[] n = part.normals();
        float[] uv = part.uvs();
        float[] shades = part.shades();
        for (int i = 0, count = part.vertexCount(); i < count; i++) {
            pose.transformPosition(p[i * 3], p[i * 3 + 1], p[i * 3 + 2], POSITION);
            normalMatrix.transform(n[i * 3], n[i * 3 + 1], n[i * 3 + 2], NORMAL).normalize();
            int vertexColour = shades == null ? colour : shade(colour, shades[i]);
            vertex(buffer, POSITION.x, POSITION.y, POSITION.z, vertexColour, uv[i * 2], uv[i * 2 + 1],
                    overlay, light, NORMAL.x, NORMAL.y, NORMAL.z);
        }
    }

    /** Как draw, но каждую вершину сначала сдвигает deformer (в пространстве сетки). */
    public static void drawDeformed(PoseStack poseStack, Part part, VertexConsumer buffer, int light, int overlay,
                                    int colour, Deformer deformer) {
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();
        float[] p = part.positions();
        float[] n = part.normals();
        float[] uv = part.uvs();
        float[] shades = part.shades();
        for (int i = 0, count = part.vertexCount(); i < count; i++) {
            POSITION.set(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]);
            deformer.apply(i, POSITION);
            pose.transformPosition(POSITION);
            normalMatrix.transform(n[i * 3], n[i * 3 + 1], n[i * 3 + 2], NORMAL).normalize();
            int vertexColour = shades == null ? colour : shade(colour, shades[i]);
            vertex(buffer, POSITION.x, POSITION.y, POSITION.z, vertexColour, uv[i * 2], uv[i * 2 + 1],
                    overlay, light, NORMAL.x, NORMAL.y, NORMAL.z);
        }
    }

    /** Вершина сетки: цвет ARGB одним числом, как у рендереров. */
    public static void vertex(VertexConsumer buffer, float x, float y, float z, int argb, float u, float v,
                              int overlay, int light, float nx, float ny, float nz) {
        buffer.vertex(x, y, z, ((argb >> 16) & 0xFF) / 255.0f, ((argb >> 8) & 0xFF) / 255.0f, (argb & 0xFF) / 255.0f,
                ((argb >>> 24) & 0xFF) / 255.0f, u, v, overlay, light, nx, ny, nz);
    }

    /** ARGB, умноженный по каналам RGB на затенение 0…1. */
    private static int shade(int argb, float k) {
        int r = Math.round(((argb >> 16) & 0xFF) * k);
        int g = Math.round(((argb >> 8) & 0xFF) * k);
        int b = Math.round((argb & 0xFF) * k);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /** Та же сетка цветом без текстуры — для свечения поверх (аддитивный тип рендера). */
    public static void drawGlow(PoseStack poseStack, Part part, VertexConsumer buffer, float r, float g, float b,
                                float a) {
        Matrix4f pose = poseStack.last().pose();
        float[] p = part.positions();
        for (int i = 0, count = part.vertexCount(); i < count; i++) {
            buffer.vertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).color(r, g, b, a).endVertex();
        }
    }

    private void load() {
        Map<String, Part> loadedParts = new HashMap<>();
        Map<String, float[]> loadedExtras = new HashMap<>();
        try (Reader reader = Minecraft.getInstance().getResourceManager().openAsReader(location)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("parts").entrySet()) {
                JsonObject part = entry.getValue().getAsJsonObject();
                loadedParts.put(entry.getKey(), new Part(floats(part.getAsJsonArray("v")),
                        floats(part.getAsJsonArray("n")), floats(part.getAsJsonArray("uv")),
                        part.has("s") ? floats(part.getAsJsonArray("s")) : null,
                        part.has("a") ? floats(part.getAsJsonArray("a")) : null));
            }
            if (root.has("extras")) {
                for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("extras").entrySet()) {
                    loadedExtras.put(entry.getKey(), floats(entry.getValue().getAsJsonArray()));
                }
            }
        } catch (IOException | RuntimeException e) {
            WotwMod.LOGGER.error("mesh {} not loaded", location, e);
        }
        extras = loadedExtras;
        parts = loadedParts;
    }

    private static float[] floats(JsonArray array) {
        float[] out = new float[array.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = array.get(i).getAsFloat();
        }
        return out;
    }
}
