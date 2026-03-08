package de.nexusrealms.atomicoffe.script;

import de.nexusrealms.atomicoffe.api.*;
import de.nexusrealms.atomicoffe.resource.ScriptResourceLoader;
import de.nexusrealms.atomicoffe.event.LuaEventBus;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Singleton that manages the lifecycle of Lua scripts:
 * <ul>
 *   <li>Ensures script directories exist on disk.</li>
 *   <li>Creates a fresh {@link LuaRuntime} per phase.</li>
 *   <li>Injects the correct API globals for each phase.</li>
 *   <li>Executes every {@code .lua} file found in the phase directory.</li>
 *   <li>Exposes a {@link #reload(ScriptPhase...)} method used by the reload command.</li>
 * </ul>
 */
public class ScriptManager {

    public static final ScriptManager INSTANCE = new ScriptManager();
    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/scripts");

    /** Root of all script folders: {@code <gameDir>/atomicoffe/}. */
    private final Path scriptsRoot;

    /**
     * Persistent {@link RecipeAPI} instance whose pending lists survive
     * across the phase load and the Fabric recipe-loading event window.
     */
    private final RecipeAPI recipeAPI = new RecipeAPI();

    /**
     * Persistent {@link ConfigAPI} instance — shared across all phases so that
     * data written by a server script is readable by a startup script on next launch.
     */
    private final ConfigAPI configAPI = new ConfigAPI();

    private ScriptManager() {
        this.scriptsRoot = FabricLoader.getInstance().getGameDir().resolve("atomicoffe");
    }

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    /** Returns the shared {@link RecipeAPI} used across both the script phase and the mixin. */
    public RecipeAPI getRecipeAPI() {
        return recipeAPI;
    }

    /** Returns the shared {@link ConfigAPI} so it can be persisted between reloads. */
    public ConfigAPI getConfigAPI() {
        return configAPI;
    }

    /**
     * Load (or reload) all scripts in the given phase(s).
     *
     * @param phases one or more phases to load
     * @return total number of scripts that executed without errors
     */
    public int reload(ScriptPhase... phases) {
        LuaEventBus.INSTANCE.clear();
        // Clear stale Lua command handlers so scripts re-register fresh handlers.
        // Brigadier nodes are kept alive (they dispatch via liveCommands at call time).
        CommandAPI.clearLiveCommands();
        // Clear loot removal rules so scripts can re-register them on reload.
        LootAPI.clearRules();
        // Cancel all scheduled tasks so they don't accumulate across reloads.
        SchedulerAPI.clearAll();
        int total = 0;
        for (ScriptPhase phase : phases) {
            total += loadPhase(phase);
        }
        return total;
    }

    /**
     * Load client scripts using a caller-supplied {@link LuaRuntime} that has
     * already had client-specific APIs (e.g. {@code ClientAPI}) injected.
     * Only the file-loading / execution step is performed.
     *
     * @param phase   the phase (should be CLIENT)
     * @param runtime the pre-configured runtime to run scripts in
     * @return number of scripts executed successfully
     */
    public int loadPhaseIntoRuntime(ScriptPhase phase, LuaRuntime runtime) {
        Path dir = scriptsRoot.resolve(phase.directory);
        ensureDirectory(dir);

        // Inject shared APIs (config, resources, etc.) that are not environment-specific.
        // The CLIENT case in injectAPIs is a no-op, so client-only APIs injected by the
        // caller (e.g. ClientAPI) are preserved.
        injectAPIs(runtime, phase);

        List<Path> scripts = collectScripts(dir);
        if (scripts.isEmpty()) {
            LOGGER.debug("[Lua] No scripts found in {} for phase {}", dir, phase.displayName);
            return 0;
        }

        LOGGER.info("[Lua] Loading {} {} script(s)...", scripts.size(), phase.displayName);

        int successCount = 0;
        for (Path script : scripts) {
            if (runtime.execute(script)) successCount++;
        }
        LOGGER.info("[Lua] {} phase: {}/{} scripts loaded.", phase.displayName, successCount, scripts.size());
        return successCount;
    }

    /**
     * Load all {@code .lua} scripts in the directory for {@code phase}.
     *
     * <p>This creates a fresh {@link LuaRuntime}, injects APIs appropriate for
     * the phase, and executes every script file in alphabetical order.
     *
     * @param phase the phase to load
     * @return number of scripts executed successfully
     */
    public int loadPhase(ScriptPhase phase) {
        Path dir = scriptsRoot.resolve(phase.directory);
        ensureDirectory(dir);

        List<Path> scripts = collectScripts(dir);
        if (scripts.isEmpty()) {
            LOGGER.debug("[Lua] No scripts found in {} for phase {}", dir, phase.displayName);
            return 0;
        }

        LOGGER.info("[Lua] Loading {} {} script(s)...", scripts.size(), phase.displayName);

        LuaRuntime runtime = new LuaRuntime(LuaEventBus.INSTANCE);
        injectAPIs(runtime, phase);

        int successCount = 0;
        for (Path script : scripts) {
            if (runtime.execute(script)) {
                successCount++;
            }
        }

        LOGGER.info("[Lua] {} phase: {}/{} scripts loaded successfully.",
                phase.displayName, successCount, scripts.size());
        return successCount;
    }

    // -----------------------------------------------------------------------
    // Internal helpers
    // -----------------------------------------------------------------------

    /**
     * Inject the API globals into {@code runtime} appropriate for the given phase.
     */
    private void injectAPIs(LuaRuntime runtime, ScriptPhase phase) {
        // Always available in every phase
        GlobalAPI.inject(runtime);
        configAPI.inject(runtime);            // config.get / config.set / …
        ScriptResourceLoader.inject(runtime); // resources.assetsPath / …

        switch (phase) {
            case STARTUP -> {
                // Item and block registration APIs (only useful during mod init)
                runtime.setGlobal("ItemRegistry", ItemRegistryAPI.buildLuaTable());
                runtime.setGlobal("BlockRegistry", BlockRegistryAPI.buildLuaTable());
                // Fluid, mob-effect, and creative-tab registration (STARTUP only)
                runtime.setGlobal("FluidRegistry",     FluidRegistryAPI.buildLuaTable());
                runtime.setGlobal("MobEffectRegistry", MobEffectRegistryAPI.buildLuaTable());
                CreativeTabAPI.inject(runtime);
                // Recipe API is also available at startup so scripts can pre-queue recipes
                runtime.setGlobal("Recipes", recipeAPI.buildLuaTable());
                // Tag manipulation — writes JSON files to atomicoffe/data/ for next reload
                TagAPI.inject(runtime);
                // Custom command registration (queued and registered later via Brigadier)
                CommandAPI.inject(runtime);
            }
            case SERVER -> {
                // Full recipe API for server scripts
                runtime.setGlobal("Recipes", recipeAPI.buildLuaTable());
                // Server-side networking: send packets to clients, listen for client packets
                NetworkAPI.clearListeners();
                NetworkAPI.inject(runtime);
                // World interaction (requires running server — safe here)
                WorldAPI.inject(runtime);
                // Loot table convenience helpers
                LootAPI.inject(runtime);
                // Commands also usable in server phase for dynamic re-registration
                CommandAPI.inject(runtime);
                // Server-level queries: broadcast, getPlayers, runCommand, weather, etc.
                ServerAPI.inject(runtime);
                // Scoreboard read/write
                ScoreboardAPI.inject(runtime);
                // Per-player persistent data
                PlayerDataAPI.inject(runtime);
                // Tick-based scheduling
                SchedulerAPI.inject(runtime);
            }
            case CLIENT -> {
                // Tick-based scheduling (client side)
                SchedulerAPI.inject(runtime);
                // Per-player data readable on client too
                PlayerDataAPI.inject(runtime);
                // Client API is injected by AtomicoffeClient after this method is called
                // because it requires @Environment(EnvType.CLIENT) classes.
            }
        }
    }

    /**
     * Returns a sorted list of all {@code .lua} files in {@code dir}
     * (non-recursive — nested directories are ignored for now).
     */
    private static List<Path> collectScripts(Path dir) {
        try (Stream<Path> stream = Files.list(dir)) {
            return stream
                    .filter(p -> p.toString().endsWith(".lua"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            LOGGER.error("[Lua] Failed to list scripts in {}: {}", dir, e.getMessage());
            return List.of();
        }
    }

    /**
     * Create the directory (and any parents) if it does not already exist.
     */
    private static void ensureDirectory(Path dir) {
        if (!Files.exists(dir)) {
            try {
                Files.createDirectories(dir);
                LOGGER.info("[Lua] Created script directory: {}", dir);
            } catch (IOException e) {
                LOGGER.error("[Lua] Could not create script directory {}: {}", dir, e.getMessage());
            }
        }
    }
}
