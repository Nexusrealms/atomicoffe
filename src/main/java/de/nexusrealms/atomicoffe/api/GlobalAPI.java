package de.nexusrealms.atomicoffe.api;

import de.nexusrealms.atomicoffe.event.LuaEventBus;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import org.luaj.vm2.LuaFunction;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.lib.OneArgFunction;
import org.luaj.vm2.lib.TwoArgFunction;
import org.luaj.vm2.lib.VarArgFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Injects the common global API symbols into a {@link LuaRuntime}:
 * <ul>
 *   <li>{@code onEvent(id, fn)} – register a Lua callback for an event</li>
 *   <li>{@code print(msg)}      – redirect to the mod logger</li>
 *   <li>{@code logger}          – table with info / warn / error functions</li>
 * </ul>
 */
public class GlobalAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/script");

    private GlobalAPI() {}

    /**
     * Inject all global API symbols into the given runtime.
     *
     * @param runtime the runtime whose globals will be populated
     */
    public static void inject(LuaRuntime runtime) {
        LuaEventBus bus = runtime.getEventBus();

        // ------------------------------------------------------------------
        // onEvent(eventId, fn)
        // ------------------------------------------------------------------
        runtime.setGlobal("onEvent", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue eventId, LuaValue fn) {
                if (!eventId.isstring()) {
                    LOGGER.warn("[Lua] onEvent: first argument must be a string event id");
                    return LuaValue.NIL;
                }
                if (!fn.isfunction()) {
                    LOGGER.warn("[Lua] onEvent: second argument must be a function");
                    return LuaValue.NIL;
                }
                bus.register(eventId.tojstring(), (LuaFunction) fn);
                return LuaValue.NIL;
            }
        });

        // ------------------------------------------------------------------
        // print(msg, ...) – override default LuaJ print
        // ------------------------------------------------------------------
        runtime.setGlobal("print", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                StringBuilder sb = new StringBuilder();
                for (int i = 1; i <= args.narg(); i++) {
                    if (i > 1) sb.append('\t');
                    sb.append(args.arg(i).tojstring());
                }
                LOGGER.info("[Lua] {}", sb);
                return LuaValue.NIL;
            }
        });

        // ------------------------------------------------------------------
        // logger.info / logger.warn / logger.error
        // ------------------------------------------------------------------
        LuaTable loggerTable = new LuaTable();
        loggerTable.set("info", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue msg) {
                LOGGER.info("[Lua] {}", msg.tojstring());
                return LuaValue.NIL;
            }
        });
        loggerTable.set("warn", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue msg) {
                LOGGER.warn("[Lua] {}", msg.tojstring());
                return LuaValue.NIL;
            }
        });
        loggerTable.set("error", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue msg) {
                LOGGER.error("[Lua] {}", msg.tojstring());
                return LuaValue.NIL;
            }
        });
        runtime.setGlobal("logger", loggerTable);
    }
}
