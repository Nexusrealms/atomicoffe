package de.nexusrealms.atomicoffe.api;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import de.nexusrealms.atomicoffe.Atomicoffe;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import net.fabricmc.loader.api.FabricLoader;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Lua global {@code data} — per-player persistent key/value storage.
 *
 * <p>Data is stored as JSON at {@code <gameDir>/atomicoffe/playerdata/<uuid>.json}.
 *
 * <pre>
 *   data.set(uuid, key, value)
 *   data.get(uuid, key)          → value or nil
 *   data.has(uuid, key)          → boolean
 *   data.delete(uuid, key)
 *   data.getAll(uuid)            → table of all key/value pairs
 *   data.clear(uuid)             → removes all data for that player
 * </pre>
 */
public class PlayerDataAPI {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path DATA_DIR = FabricLoader.getInstance()
            .getGameDir().resolve("atomicoffe").resolve("playerdata");

    public static void inject(LuaRuntime runtime) {
        LuaTable dataApi = new LuaTable();

        // data.set(uuid, key, value)
        dataApi.set("set", new ThreeArgFunction() {
            @Override public LuaValue call(LuaValue uuid, LuaValue key, LuaValue value) {
                try {
                    JsonObject obj = readData(uuid.checkjstring());
                    obj.add(key.checkjstring(), toJson(value));
                    writeData(uuid.checkjstring(), obj);
                } catch (Exception e) {
                    Atomicoffe.LOGGER.warn("[PlayerData] set error: {}", e.getMessage());
                }
                return LuaValue.NIL;
            }
        });

        // data.get(uuid, key) → value or nil
        dataApi.set("get", new TwoArgFunction() {
            @Override public LuaValue call(LuaValue uuid, LuaValue key) {
                try {
                    JsonObject obj = readData(uuid.checkjstring());
                    JsonElement el = obj.get(key.checkjstring());
                    if (el == null || el.isJsonNull()) return LuaValue.NIL;
                    return fromJson(el);
                } catch (Exception e) {
                    Atomicoffe.LOGGER.warn("[PlayerData] get error: {}", e.getMessage());
                    return LuaValue.NIL;
                }
            }
        });

        // data.has(uuid, key) → boolean
        dataApi.set("has", new TwoArgFunction() {
            @Override public LuaValue call(LuaValue uuid, LuaValue key) {
                JsonObject obj = readData(uuid.checkjstring());
                return LuaBoolean.valueOf(obj.has(key.checkjstring()));
            }
        });

        // data.delete(uuid, key)
        dataApi.set("delete", new TwoArgFunction() {
            @Override public LuaValue call(LuaValue uuid, LuaValue key) {
                try {
                    JsonObject obj = readData(uuid.checkjstring());
                    obj.remove(key.checkjstring());
                    writeData(uuid.checkjstring(), obj);
                } catch (Exception e) {
                    Atomicoffe.LOGGER.warn("[PlayerData] delete error: {}", e.getMessage());
                }
                return LuaValue.NIL;
            }
        });

        // data.getAll(uuid) → table
        dataApi.set("getAll", new OneArgFunction() {
            @Override public LuaValue call(LuaValue uuid) {
                LuaTable result = new LuaTable();
                JsonObject obj = readData(uuid.checkjstring());
                for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                    result.rawset(LuaValue.valueOf(entry.getKey()), fromJson(entry.getValue()));
                }
                return result;
            }
        });

        // data.clear(uuid)
        dataApi.set("clear", new OneArgFunction() {
            @Override public LuaValue call(LuaValue uuid) {
                try {
                    writeData(uuid.checkjstring(), new JsonObject());
                } catch (Exception e) {
                    Atomicoffe.LOGGER.warn("[PlayerData] clear error: {}", e.getMessage());
                }
                return LuaValue.NIL;
            }
        });

        runtime.setGlobal("data", dataApi);
    }

    // ── File I/O ──────────────────────────────────────────────────────────────

    private static JsonObject readData(String uuid) {
        Path file = getFile(uuid);
        if (!Files.exists(file)) return new JsonObject();
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject obj = GSON.fromJson(json, JsonObject.class);
            return obj != null ? obj : new JsonObject();
        } catch (IOException e) {
            Atomicoffe.LOGGER.warn("[PlayerData] Failed to read {}: {}", file, e.getMessage());
            return new JsonObject();
        }
    }

    private static void writeData(String uuid, JsonObject playerData) {
        try {
            Files.createDirectories(DATA_DIR);
            Files.writeString(getFile(uuid), GSON.toJson(playerData), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Atomicoffe.LOGGER.warn("[PlayerData] Failed to save data for {}: {}", uuid, e.getMessage());
        }
    }

    private static Path getFile(String uuid) {
        return DATA_DIR.resolve(uuid + ".json");
    }

    // ── Type conversion ───────────────────────────────────────────────────────

    private static JsonElement toJson(LuaValue v) {
        if (v.isnil())    return com.google.gson.JsonNull.INSTANCE;
        if (v.isboolean()) return new com.google.gson.JsonPrimitive(v.toboolean());
        if (v.isint())    return new com.google.gson.JsonPrimitive(v.toint());
        if (v.isnumber()) return new com.google.gson.JsonPrimitive(v.todouble());
        return new com.google.gson.JsonPrimitive(v.tojstring());
    }

    private static LuaValue fromJson(JsonElement el) {
        if (el == null || el.isJsonNull()) return LuaValue.NIL;
        if (el.isJsonPrimitive()) {
            com.google.gson.JsonPrimitive p = el.getAsJsonPrimitive();
            if (p.isBoolean()) return LuaBoolean.valueOf(p.getAsBoolean());
            if (p.isNumber()) {
                double d = p.getAsDouble();
                if (d == Math.floor(d) && !Double.isInfinite(d)) return LuaValue.valueOf((int) d);
                return LuaValue.valueOf(d);
            }
            return LuaValue.valueOf(p.getAsString());
        }
        return LuaValue.valueOf(el.toString());
    }
}
