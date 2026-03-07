package de.nexusrealms.atomicoffe.resource;

import de.nexusrealms.atomicoffe.script.LuaRuntime;
import net.fabricmc.loader.api.FabricLoader;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.*;

/**
 * Sets up the {@code <gameDir>/atomicoffe/assets/} directory that mod-pack authors
 * and script writers can use to ship custom textures, models, sounds, and lang files
 * that are automatically loaded as a resource pack.
 *
 * <h3>Directory layout expected by Minecraft:</h3>
 * <pre>
 *   &lt;gameDir&gt;/atomicoffe/assets/
 *     &lt;namespace&gt;/
 *       textures/item/my_item.png
 *       models/item/my_item.json
 *       lang/en_us.json
 * </pre>
 *
 * <h3>Lua API (global {@code resources}):</h3>
 * <pre>
 *   resources.assetsPath()   → "/path/to/atomicoffe/assets"
 *   resources.dataPath()     → "/path/to/atomicoffe/data"
 *   resources.exists(relPath) → boolean
 *   resources.read(relPath)  → string | nil
 *   resources.write(relPath, content)
 * </pre>
 */
public class ScriptResourceLoader {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/resources");
    private static final Path ASSETS_ROOT =
            FabricLoader.getInstance().getGameDir().resolve("atomicoffe").resolve("assets");
    private static final Path DATA_ROOT =
            FabricLoader.getInstance().getGameDir().resolve("atomicoffe").resolve("data");

    // -----------------------------------------------------------------------
    // Setup (call during onInitialize / onInitializeClient)
    // -----------------------------------------------------------------------

    /** Returns the root path for script assets: {@code <gameDir>/atomicoffe/assets/}. */
    public static Path getAssetsRoot() { return ASSETS_ROOT; }

    /** Returns the pack root (parent of assets/): {@code <gameDir>/atomicoffe/}. */
    public static Path getPackRoot() { return ASSETS_ROOT.getParent(); }

    /** Creates the assets and data directories if they do not exist. */
    public static void ensureDirs() {
        ensureDir(ASSETS_ROOT);
        ensureDir(DATA_ROOT);
        ensurePackMeta(ASSETS_ROOT.getParent()); // <gameDir>/atomicoffe/pack.mcmeta
        LOGGER.info("[resources] Script asset directories ready:");
        LOGGER.info("[resources]   assets → {}", ASSETS_ROOT);
        LOGGER.info("[resources]   data   → {}", DATA_ROOT);
    }

    /** Writes a {@code pack.mcmeta} at {@code packRoot} if absent. */
    private static void ensurePackMeta(Path packRoot) {
        Path meta = packRoot.resolve("pack.mcmeta");
        if (java.nio.file.Files.exists(meta)) return;
        try {
            java.nio.file.Files.writeString(meta,
                    "{\n" +
                    "  \"pack\": {\n" +
                    "    \"pack_format\": 34,\n" +
                    "    \"description\": \"Atomicoffe Script Assets\"\n" +
                    "  }\n" +
                    "}\n");
        } catch (java.io.IOException e) {
            LOGGER.warn("[resources] Could not write pack.mcmeta: {}", e.getMessage());
        }
    }

    // -----------------------------------------------------------------------
    // Lua API injection
    // -----------------------------------------------------------------------

    /** Injects the {@code resources} global into the given runtime. */
    public static void inject(LuaRuntime runtime) {
        LuaTable t = new LuaTable();

        // resources.assetsPath() → string
        t.set("assetsPath", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaString.valueOf(ASSETS_ROOT.toAbsolutePath().toString());
            }
        });

        // resources.dataPath() → string
        t.set("dataPath", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaString.valueOf(DATA_ROOT.toAbsolutePath().toString());
            }
        });

        // resources.exists(relPath) → boolean
        t.set("exists", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue relPath) {
                return LuaBoolean.valueOf(Files.exists(ASSETS_ROOT.resolve(relPath.checkjstring())));
            }
        });

        // resources.read(relPath) → string | nil
        t.set("read", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue relPath) {
                Path target = ASSETS_ROOT.resolve(relPath.checkjstring());
                if (!Files.exists(target)) return LuaNil.NIL;
                try {
                    return LuaString.valueOf(Files.readString(target));
                } catch (IOException e) {
                    return LuaNil.NIL;
                }
            }
        });

        // resources.write(relPath, content)
        t.set("write", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue relPath, LuaValue content) {
                Path target = ASSETS_ROOT.resolve(relPath.checkjstring());
                try {
                    Files.createDirectories(target.getParent());
                    Files.writeString(target, content.checkjstring());
                } catch (IOException e) {
                    LOGGER.error("[resources] Failed to write {}: {}", relPath, e.getMessage());
                }
                return LuaNil.NIL;
            }
        });

        // resources.list(relPath) → table of filenames
        t.set("list", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue relPath) {
                Path dir = ASSETS_ROOT.resolve(relPath.checkjstring());
                LuaTable result = new LuaTable();
                if (!Files.isDirectory(dir)) return result;
                try {
                    int i = 1;
                    for (Path p : Files.list(dir).sorted().toArray(Path[]::new)) {
                        result.set(i++, LuaString.valueOf(p.getFileName().toString()));
                    }
                } catch (IOException e) {
                    LOGGER.error("[resources] Failed to list {}: {}", dir, e.getMessage());
                }
                return result;
            }
        });

        runtime.setGlobal("resources", t);
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private static void ensureDir(Path dir) {
        if (!Files.exists(dir)) {
            try {
                Files.createDirectories(dir);
            } catch (IOException e) {
                LOGGER.error("[resources] Could not create directory {}: {}", dir, e.getMessage());
            }
        }
    }
}
