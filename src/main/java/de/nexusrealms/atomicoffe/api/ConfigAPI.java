package de.nexusrealms.atomicoffe.api;

import com.google.gson.*;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import net.fabricmc.loader.api.FabricLoader;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.*;

/**
 * Persistent key-value config store backed by a JSON file at
 * {@code <gameDir>/atomicoffe/config.json}.
 *
 * <p>Lua API (global {@code config}):
 * <pre>
 *   config.get("key")          → value | nil
 *   config.set("key", value)   → saves immediately
 *   config.delete("key")       → removes key, saves
 *   config.save()              → explicit flush to disk
 * </pre>
 */
public class ConfigAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path configPath;
    private JsonObject data;

    public ConfigAPI() {
        this.configPath = FabricLoader.getInstance()
                .getGameDir()
                .resolve("atomicoffe")
                .resolve("config.json");
        this.data = load();
    }

    // -----------------------------------------------------------------------
    // Persistence helpers
    // -----------------------------------------------------------------------

    private JsonObject load() {
        if (!Files.exists(configPath)) return new JsonObject();
        try (Reader r = Files.newBufferedReader(configPath)) {
            JsonElement el = JsonParser.parseReader(r);
            if (el.isJsonObject()) return el.getAsJsonObject();
        } catch (IOException e) {
            LOGGER.error("[config] Failed to read config.json: {}", e.getMessage());
        }
        return new JsonObject();
    }

    public void save() {
        try {
            Files.createDirectories(configPath.getParent());
            Files.writeString(configPath, GSON.toJson(data));
        } catch (IOException e) {
            LOGGER.error("[config] Failed to write config.json: {}", e.getMessage());
        }
    }

    // -----------------------------------------------------------------------
    // Lua table builder
    // -----------------------------------------------------------------------

    public void inject(LuaRuntime runtime) {
        LuaTable t = new LuaTable();
        ConfigAPI self = this;

        // config.get("key") → value | nil
        t.set("get", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue key) {
                String k = key.checkjstring();
                if (!self.data.has(k)) return LuaNil.NIL;
                return jsonToLua(self.data.get(k));
            }
        });

        // config.set("key", value) → nil  (auto-saves)
        t.set("set", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue key, LuaValue value) {
                String k = key.checkjstring();
                if (value.isnil()) {
                    self.data.remove(k);
                } else if (value.isnumber()) {
                    self.data.addProperty(k, value.todouble());
                } else if (value.isboolean()) {
                    self.data.addProperty(k, value.toboolean());
                } else {
                    self.data.addProperty(k, value.tojstring());
                }
                self.save();
                return LuaNil.NIL;
            }
        });

        // config.delete("key") → nil
        t.set("delete", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue key) {
                self.data.remove(key.checkjstring());
                self.save();
                return LuaNil.NIL;
            }
        });

        // config.save() → nil
        t.set("save", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                self.save();
                return LuaNil.NIL;
            }
        });

        // config.has("key") → boolean
        t.set("has", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue key) {
                return LuaBoolean.valueOf(self.data.has(key.checkjstring()));
            }
        });

        runtime.setGlobal("config", t);
    }

    // -----------------------------------------------------------------------
    // Conversion helpers
    // -----------------------------------------------------------------------

    private static LuaValue jsonToLua(JsonElement el) {
        if (el.isJsonNull()) return LuaNil.NIL;
        if (el.isJsonPrimitive()) {
            JsonPrimitive p = el.getAsJsonPrimitive();
            if (p.isBoolean()) return LuaBoolean.valueOf(p.getAsBoolean());
            if (p.isNumber())  return LuaDouble.valueOf(p.getAsDouble());
            return LuaString.valueOf(p.getAsString());
        }
        // Arrays and objects are returned as their JSON string
        return LuaString.valueOf(el.toString());
    }
}
