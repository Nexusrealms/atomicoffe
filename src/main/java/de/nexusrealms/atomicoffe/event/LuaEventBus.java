package de.nexusrealms.atomicoffe.event;

import org.luaj.vm2.LuaFunction;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Central event bus for Lua scripts.  Java-side Fabric event hooks call
 * {@link #fire(String, LuaTable)} to invoke all Lua callbacks registered
 * for a given event identifier.
 */
public class LuaEventBus {

    public static final LuaEventBus INSTANCE = new LuaEventBus();
    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/events");

    /** event-id → list of Lua callback functions */
    private final Map<String, List<LuaFunction>> listeners = new HashMap<>();

    private LuaEventBus() {}

    // -----------------------------------------------------------------------
    // Registration (called from scripts via the global onEvent() binding)
    // -----------------------------------------------------------------------

    /**
     * Register a Lua function to be called when {@code eventId} fires.
     *
     * @param eventId  dot-separated event identifier, e.g. {@code "player.logged_in"}
     * @param function the Lua callback (receives a single context table argument)
     */
    public void register(String eventId, LuaFunction function) {
        listeners.computeIfAbsent(eventId, k -> new ArrayList<>()).add(function);
    }

    // -----------------------------------------------------------------------
    // Firing (called from Java-side Fabric event hooks)
    // -----------------------------------------------------------------------

    /**
     * Invoke all Lua callbacks registered for {@code eventId}.
     *
     * @param eventId the event identifier
     * @param context a LuaTable containing event-specific data passed to scripts
     */
    public void fire(String eventId, LuaTable context) {
        List<LuaFunction> callbacks = listeners.get(eventId);
        if (callbacks == null || callbacks.isEmpty()) return;

        LuaValue arg = context != null ? context : LuaValue.NIL;
        for (LuaFunction fn : callbacks) {
            try {
                fn.call(arg);
            } catch (Exception e) {
                LOGGER.error("[Lua] Error in '{}' callback: {}", eventId, e.getMessage(), e);
            }
        }
    }

    /**
     * Fire an event with no context data attached.
     *
     * @param eventId the event identifier
     */
    public void fire(String eventId) {
        fire(eventId, new LuaTable());
    }

    /**
     * Fire a cancellable event. Returns {@code true} if every handler allows the
     * action (none returned an explicit {@code false}), or {@code false} if any
     * handler cancelled it by returning {@code false}.
     *
     * <p>A handler that returns {@code nil} or nothing is treated as "allow".
     *
     * @param eventId the event identifier
     * @param context a LuaTable containing event-specific data
     * @return {@code true} if the event should proceed; {@code false} if cancelled
     */
    public boolean fireCancellable(String eventId, LuaTable context) {
        List<LuaFunction> callbacks = listeners.get(eventId);
        if (callbacks == null || callbacks.isEmpty()) return true;

        LuaValue arg = context != null ? context : LuaValue.NIL;
        for (LuaFunction fn : callbacks) {
            try {
                LuaValue result = fn.call(arg);
                if (result.isboolean() && !result.toboolean()) {
                    return false; // explicitly cancelled
                }
            } catch (Exception e) {
                LOGGER.error("[Lua] Error in '{}' callback: {}", eventId, e.getMessage(), e);
            }
        }
        return true; // allowed
    }

    // -----------------------------------------------------------------------
    // Lifecycle
    // -----------------------------------------------------------------------

    /**
     * Remove all registered listeners.  Must be called before re-loading scripts
     * so stale callbacks from the previous load are not retained.
     */
    public void clear() {
        listeners.clear();
        LOGGER.debug("[Lua] Event bus cleared.");
    }

    /**
     * Returns the total number of registered callbacks across all events.
     */
    public int listenerCount() {
        return listeners.values().stream().mapToInt(List::size).sum();
    }
}
