package ru.ban.wotw.client.model;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import ru.ban.wotw.WotwMod;

/**
 * Гладкие сетки костей триножника (tools/model/tripod_mesh.py): квады в
 * пространстве модели GeckoLib, рисуются вместо кубов кости.
 */
public final class TripodMesh {
    private static final ResourceLocation LOCATION =
            ResourceLocation.fromNamespaceAndPath(WotwMod.MODID, "mesh/tripod.json");
    public static final ResourceManagerReloadListener RELOAD = manager -> parts = null;

    private static Map<String, Part> parts;

    /** Вершины по четыре на квад: позиции xyz, нормали xyz, UV. */
    public record Part(float[] positions, float[] normals, float[] uvs) {
        public int vertexCount() {
            return positions.length / 3;
        }
    }

    private TripodMesh() {
    }

    public static Part part(String bone) {
        if (parts == null) {
            parts = load(Minecraft.getInstance().getResourceManager());
        }
        return parts.get(bone);
    }

    private static Map<String, Part> load(ResourceManager manager) {
        Map<String, Part> result = new HashMap<>();
        try (Reader reader = manager.openAsReader(LOCATION)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("parts");
            for (Map.Entry<String, com.google.gson.JsonElement> entry : json.entrySet()) {
                JsonObject part = entry.getValue().getAsJsonObject();
                result.put(entry.getKey(), new Part(floats(part.getAsJsonArray("v")),
                        floats(part.getAsJsonArray("n")), floats(part.getAsJsonArray("uv"))));
            }
        } catch (IOException | RuntimeException e) {
            WotwMod.LOGGER.error("tripod mesh not loaded, falling back to cubes", e);
        }
        return result;
    }

    private static float[] floats(JsonArray array) {
        float[] out = new float[array.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = array.get(i).getAsFloat();
        }
        return out;
    }
}
