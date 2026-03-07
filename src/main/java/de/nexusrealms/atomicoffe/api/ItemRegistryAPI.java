package de.nexusrealms.atomicoffe.api;

import de.nexusrealms.atomicoffe.resource.ScriptResourceLoader;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.TwoArgFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Lets Lua scripts register new items during the STARTUP phase.
 *
 * <pre>
 *   onEvent("item.registry", function(e)
 *     e.create("mymod:ruby", {maxCount=64})
 *   end)
 * </pre>
 *
 * <p><b>Note:</b> item registration <em>cannot</em> be hot-reloaded.  If a
 * startup script changes item registrations a full game restart is required.
 */
public class ItemRegistryAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/items");

    private ItemRegistryAPI() {}

    /**
     * Build the Lua table passed as the context to the {@code "item.registry"} event.
     */
    public static LuaTable buildLuaTable() {
        LuaTable t = new LuaTable();

        // e.create(id, settings_table)
        t.set("create", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue idVal, LuaValue settingsVal) {
                String idStr = idVal.isstring() ? idVal.tojstring() : null;
                if (idStr == null) {
                    LOGGER.warn("[Lua] item.create: first argument must be a string identifier");
                    return LuaValue.NIL;
                }

                Identifier id = Identifier.tryParse(idStr);
                if (id == null) {
                    LOGGER.warn("[Lua] item.create: invalid identifier '{}'", idStr);
                    return LuaValue.NIL;
                }

                // Parse optional settings table
                Item.Settings settings = new Item.Settings();
                if (settingsVal.istable()) {
                    LuaTable st = (LuaTable) settingsVal;
                    LuaValue maxCount = st.get("maxCount");
                    if (!maxCount.isnil()) {
                        settings.maxCount(maxCount.toint());
                    }
                    LuaValue maxDamage = st.get("maxDamage");
                    if (!maxDamage.isnil()) {
                        settings.maxDamage(maxDamage.toint());
                    }
                    LuaValue fireproof = st.get("fireproof");
                    if (!fireproof.isnil() && fireproof.toboolean()) {
                        settings.fireproof();
                    }
                }

                try {
                    RegistryKey<Item> key = RegistryKey.of(Registries.ITEM.getKey(), id);
                    settings.registryKey(key);
                    Item item = new Item(settings);
                    Registry.register(Registries.ITEM, id, item);
                    LOGGER.info("[Lua] Registered item: {}", id);
                    generateItemModelJson(id);
                } catch (Exception e) {
                    LOGGER.error("[Lua] Failed to register item '{}': {}", idStr, e.getMessage(), e);
                }
                return LuaValue.NIL;
            }
        });

        return t;
    }

    /**
     * Writes a default {@code models/item/<name>.json} under the script assets root
     * if the file does not already exist.  The placeholder references a texture at
     * {@code <namespace>:item/<name>.png} that the pack author can supply.
     */
    private static void generateItemModelJson(Identifier id) {
        Path assets = ScriptResourceLoader.getAssetsRoot().resolve(id.getNamespace());
        String ns   = id.getNamespace();
        String name = id.getPath();

        // models/item/<name>.json  (legacy path, still read for model data)
        Path modelFile = assets.resolve("models").resolve("item").resolve(name + ".json");
        if (!Files.exists(modelFile)) {
            String json = """
                    {
                      "parent": "item/generated",
                      "textures": {
                        "layer0": "%s:item/%s"
                      }
                    }
                    """.formatted(ns, name);
            writeFile(modelFile, json);
        }

        // items/<name>.json  (MC 1.21.4+ Item Model Definition)
        Path itemDefFile = assets.resolve("items").resolve(name + ".json");
        if (!Files.exists(itemDefFile)) writeFile(itemDefFile,
                """
                {
                  "model": {
                    "type": "minecraft:model",
                    "model": "%s:item/%s"
                  }
                }
                """.formatted(ns, name));
    }

    private static void writeFile(Path file, String content) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, content);
        } catch (IOException e) {
            LOGGER.warn("[Lua] Could not write default asset '{}': {}", file.getFileName(), e.getMessage());
        }
    }
}
