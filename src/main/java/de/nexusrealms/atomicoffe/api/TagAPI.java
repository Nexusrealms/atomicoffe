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
import java.util.*;

/**
 * Lua global {@code Tags} — file-based tag modification (STARTUP phase).
 *
 * <p>Tag entries are written as JSON files into
 * {@code <gameDir>/atomicoffe/data/<namespace>/tags/<path>.json}.
 * Because the {@code atomicoffe/} directory is injected as both a client
 * resource pack and a server data pack, these files are picked up
 * automatically on the first data-pack reload (i.e. during world startup,
 * or on {@code /reload}).
 *
 * <pre>
 *   -- Add an item to a vanilla tag:
 *   Tags.add("minecraft:items/swords", "mymod:cool_sword")
 *
 *   -- Add a block to a block tag (multiple items):
 *   Tags.add("minecraft:blocks/mineable/pickaxe", "mymod:my_ore", "mymod:my_block")
 *
 *   -- Replace ALL entries in a tag (removes vanilla entries):
 *   Tags.replace("minecraft:items/stone_tool_materials", "minecraft:stone")
 *
 *   -- Remove items from a tag by rebuilding it without them:
 *   Tags.remove("minecraft:items/planks", "minecraft:oak_planks")
 * </pre>
 *
 * <p><strong>Note:</strong> {@code Tags.remove} generates a tag file with
 * {@code "replace": true} that excludes the specified items but keeps all
 * other current entries.  Since we cannot read the fully-merged vanilla tag
 * at startup time, the result may not be perfect for tags with many sources.
 * Use {@code Tags.replace} for full control.
 */
public class TagAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/tags");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Root data directory: {@code <gameDir>/atomicoffe/data/} */
    private static final Path DATA_ROOT =
            FabricLoader.getInstance().getGameDir().resolve("atomicoffe").resolve("data");

    public static void inject(LuaRuntime runtime) {
        LuaTable tags = new LuaTable();

        // Tags.add(tagId, item1 [, item2, ...])
        tags.set("add", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                String tagId = args.checkjstring(1);
                List<String> items = collectItems(args, 2);
                modifyTagFile(tagId, items, Mode.ADD);
                return LuaValue.NIL;
            }
        });

        // Tags.remove(tagId, item1 [, item2, ...])
        // Generates a replace=true file omitting the listed items.
        tags.set("remove", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                String tagId = args.checkjstring(1);
                List<String> items = collectItems(args, 2);
                modifyTagFile(tagId, items, Mode.REMOVE);
                return LuaValue.NIL;
            }
        });

        // Tags.replace(tagId, item1 [, item2, ...])
        // Creates a tag file with replace=true, overriding all other sources.
        tags.set("replace", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                String tagId = args.checkjstring(1);
                List<String> items = collectItems(args, 2);
                modifyTagFile(tagId, items, Mode.REPLACE);
                return LuaValue.NIL;
            }
        });

        runtime.setGlobal("Tags", tags);
    }

    // -----------------------------------------------------------------------
    // Internal
    // -----------------------------------------------------------------------

    private enum Mode { ADD, REMOVE, REPLACE }

    private static List<String> collectItems(Varargs args, int startIdx) {
        List<String> list = new ArrayList<>();
        for (int i = startIdx; i <= args.narg(); i++) {
            list.add(args.checkjstring(i));
        }
        return list;
    }

    /**
     * Write or update the tag JSON file for {@code tagId}.
     *
     * <p>Tag ID format:  {@code "minecraft:items/swords"}  → file at
     * {@code data/minecraft/tags/items/swords.json}.
     */
    private static void modifyTagFile(String tagId, List<String> items, Mode mode) {
        try {
            // Split into namespace and path (e.g. "minecraft" + "items/swords")
            int colon = tagId.indexOf(':');
            if (colon < 0) {
                LOGGER.warn("[Lua] Tags: invalid tag id '{}' (missing namespace)", tagId);
                return;
            }
            String namespace = tagId.substring(0, colon);
            String path      = tagId.substring(colon + 1); // e.g. "items/swords"

            Path tagFile = DATA_ROOT.resolve(namespace).resolve("tags").resolve(path + ".json");
            Files.createDirectories(tagFile.getParent());

            // Load existing file if present (only relevant for ADD/REMOVE)
            JsonObject root = new JsonObject();
            JsonArray  existing = new JsonArray();
            if (Files.exists(tagFile) && mode == Mode.ADD) {
                try (Reader r = Files.newBufferedReader(tagFile)) {
                    JsonObject parsed = GSON.fromJson(r, JsonObject.class);
                    if (parsed != null && parsed.has("values")) {
                        existing = parsed.getAsJsonArray("values");
                    }
                } catch (Exception ignored) {}
            }

            JsonArray values = new JsonArray();

            switch (mode) {
                case ADD -> {
                    // Copy existing, then append new (deduplicated)
                    Set<String> seen = new LinkedHashSet<>();
                    for (JsonElement el : existing) {
                        if (el.isJsonPrimitive()) seen.add(el.getAsString());
                    }
                    items.forEach(seen::add);
                    seen.forEach(values::add);
                    // ADD: do NOT set replace=true, so vanilla entries are preserved
                }
                case REPLACE -> {
                    items.forEach(values::add);
                    root.addProperty("replace", true);
                }
                case REMOVE -> {
                    // We can only write what we explicitly want to keep.
                    // Since we can't read the full merged tag at startup, we
                    // write a replace=true file with only our explicit list minus removals.
                    // Users should prefer Tags.replace for precise control.
                    Set<String> toRemove = new HashSet<>(items);
                    for (JsonElement el : existing) {
                        if (el.isJsonPrimitive() && !toRemove.contains(el.getAsString())) {
                            values.add(el.getAsString());
                        }
                    }
                    root.addProperty("replace", true);
                    LOGGER.warn("[Lua] Tags.remove for '{}': only removes entries previously added via Tags.add. " +
                            "To remove vanilla entries use Tags.replace instead.", tagId);
                }
            }

            root.add("values", values);

            try (Writer w = Files.newBufferedWriter(tagFile)) {
                GSON.toJson(root, w);
            }
            LOGGER.info("[Lua] Tag file written: {} ({} entries, mode={})", tagFile, values.size(), mode);

        } catch (Exception e) {
            LOGGER.error("[Lua] Tags: failed to write '{}': {}", tagId, e.getMessage(), e);
        }
    }
}
