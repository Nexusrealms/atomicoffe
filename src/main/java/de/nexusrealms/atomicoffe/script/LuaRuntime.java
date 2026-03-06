package de.nexusrealms.atomicoffe.script;

import de.nexusrealms.atomicoffe.event.LuaEventBus;
import org.luaj.vm2.Globals;
import org.luaj.vm2.LuaError;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.jse.JsePlatform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Wraps a LuaJ {@link Globals} execution environment for a single script phase.
 * Each phase (startup / server / client) gets its own fresh {@code LuaRuntime}
 * instance so that scripts from different phases cannot interfere with each other.
 */
public class LuaRuntime {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/lua");

    /** The underlying LuaJ global environment. */
    private final Globals globals;

    /** Event bus that API globals write into when scripts call {@code onEvent()}. */
    private final LuaEventBus eventBus;

    // -----------------------------------------------------------------------
    // Construction
    // -----------------------------------------------------------------------

    public LuaRuntime(LuaEventBus eventBus) {
        this.eventBus = eventBus;
        this.globals = JsePlatform.standardGlobals();
    }

    // -----------------------------------------------------------------------
    // Global injection helpers used by API classes
    // -----------------------------------------------------------------------

    /**
     * Exposes a value (table, function, …) as a named global inside Lua scripts.
     *
     * @param name  the global name visible to Lua
     * @param value the LuaJ value to bind
     */
    public void setGlobal(String name, LuaValue value) {
        globals.set(name, value);
    }

    /** Returns the underlying {@link Globals} so API builders can work with it directly. */
    public Globals getGlobals() {
        return globals;
    }

    /** Returns the event bus so API globals can register callbacks into it. */
    public LuaEventBus getEventBus() {
        return eventBus;
    }

    // -----------------------------------------------------------------------
    // Script execution
    // -----------------------------------------------------------------------

    /**
     * Load and execute a single {@code .lua} file.
     *
     * @param scriptFile absolute path to the Lua source file
     * @return {@code true} if the script executed without errors, {@code false} otherwise
     */
    public boolean execute(Path scriptFile) {
        String fileName = scriptFile.getFileName().toString();
        LOGGER.info("[Lua] Loading script: {}", scriptFile);
        try (InputStream in = Files.newInputStream(scriptFile)) {
            LuaValue chunk = globals.load(in, "@" + fileName, "t", globals);
            chunk.call();
            return true;
        } catch (LuaError e) {
            LOGGER.error("[Lua] Script error in '{}': {}", fileName, e.getMessage());
        } catch (IOException e) {
            LOGGER.error("[Lua] Could not read script '{}': {}", fileName, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[Lua] Unexpected error in '{}': {}", fileName, e.getMessage(), e);
        }
        return false;
    }
}
