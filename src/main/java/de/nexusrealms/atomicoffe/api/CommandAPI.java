package de.nexusrealms.atomicoffe.api;

import com.mojang.brigadier.context.CommandContext;
import de.nexusrealms.atomicoffe.Atomicoffe;
import de.nexusrealms.atomicoffe.event.PlayerEventContext;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Lets Lua scripts register custom server commands from any phase.
 *
 * <h3>Design: indirect dispatch</h3>
 * <p>Brigadier nodes are registered once (at startup) and always delegate to
 * {@code liveCommands.get(name)} at <em>execution time</em>. This means that
 * after a {@code /atomicoffe reload server}, the command handler is automatically
 * updated — no duplicate Brigadier nodes, no stale closures.
 *
 * <p>Commands added from {@code server_scripts/} during a running server are
 * registered dynamically into the live dispatcher and the command tree is synced
 * to all connected players.
 *
 * <h3>Lua API (global {@code command}):</h3>
 * <pre>
 *   command.register("greet", function(ctx)
 *     if ctx.player then
 *       ctx.player.tell("Hello " .. ctx.player.name .. "!")
 *     else
 *       ctx.reply("Hello from the console!")
 *     end
 *   end)
 * </pre>
 */
public class CommandAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/commands");

    /**
     * The live handler map: name → current LuaFunction.
     * Updated every time a script calls {@code command.register()} and on reload.
     */
    private static final Map<String, LuaFunction> liveCommands = new LinkedHashMap<>();

    /**
     * Tracks which command names already have Brigadier literal nodes in the
     * current server's dispatcher (so we never add duplicate nodes).
     * Cleared at the start of each {@link CommandRegistrationCallback} invocation
     * (i.e. fresh server start / map load).
     */
    private static final Set<String> registeredInBrigadier = new HashSet<>();

    // -----------------------------------------------------------------------
    // Lua table injection
    // -----------------------------------------------------------------------

    public static void inject(LuaRuntime runtime) {
        LuaTable t = new LuaTable();

        // command.register("name", fn)
        t.set("register", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue name, LuaValue fn) {
                String cmdName = name.checkjstring();
                LuaFunction handler = (LuaFunction) fn.checkfunction();

                // Update the live handler (this is what executes when the command runs, even
                // for commands that were registered in Brigadier at a previous phase).
                liveCommands.put(cmdName, handler);

                // If the server is already running and this name isn't yet in Brigadier,
                // dynamically add the node and sync the command tree to all players.
                MinecraftServer server = Atomicoffe.currentServer;
                if (server != null && registeredInBrigadier.add(cmdName)) {
                    server.execute(() -> {
                        server.getCommandManager().getDispatcher().register(
                                CommandManager.literal(cmdName)
                                        .executes(ctx -> executeLuaCommand(ctx, cmdName))
                        );
                        // Sync updated command tree to all online players
                        server.getPlayerManager().getPlayerList().forEach(
                                player -> server.getCommandManager().sendCommandTree(player)
                        );
                        LOGGER.info("[commands] Dynamically registered /{}", cmdName);
                    });
                }

                return LuaNil.NIL;
            }
        });

        runtime.setGlobal("command", t);
    }

    // -----------------------------------------------------------------------
    // Brigadier registration (called once from Atomicoffe.onInitialize)
    // -----------------------------------------------------------------------

    /**
     * Registers the Fabric {@link CommandRegistrationCallback} listener.
     * When the server builds its command tree (fresh server or map load), every
     * name currently in {@link #liveCommands} gets a Brigadier literal node.
     * The callback clears {@link #registeredInBrigadier} first so the set
     * accurately reflects the new dispatcher.
     */
    public static void registerCommandCallback() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            // Dispatcher is being rebuilt from scratch — reset our tracking set.
            registeredInBrigadier.clear();

            if (liveCommands.isEmpty()) return;
            LOGGER.info("[commands] Registering {} Lua command(s) with Brigadier...", liveCommands.size());

            for (String name : liveCommands.keySet()) {
                // Capture the NAME (not the function) — handler is looked up at call time.
                dispatcher.register(
                        CommandManager.literal(name)
                                .executes(ctx -> executeLuaCommand(ctx, name))
                );
                registeredInBrigadier.add(name);
                LOGGER.debug("[commands] Registered /{}", name);
            }
        });
    }

    /**
     * Clears the live command handler map.
     * Called by {@link de.nexusrealms.atomicoffe.script.ScriptManager#reload} before
     * re-running scripts so that removed commands stop executing and stale handlers
     * don't linger. {@link #registeredInBrigadier} is intentionally kept intact so
     * that commands already wired into the live dispatcher are not re-added as
     * duplicate nodes when scripts call {@code command.register()} again.
     */
    public static void clearLiveCommands() {
        liveCommands.clear();
    }

    // -----------------------------------------------------------------------
    // Execution helper — looks up handler at call time
    // -----------------------------------------------------------------------

    private static int executeLuaCommand(CommandContext<ServerCommandSource> ctx, String cmdName) {
        LuaFunction fn = liveCommands.get(cmdName);
        if (fn == null) {
            ctx.getSource().sendFeedback(
                    () -> Text.literal("[atomicoffe] Command '/" + cmdName +
                            "' has no handler (was it removed in a reload?)."), false);
            return 0;
        }

        ServerCommandSource source = ctx.getSource();
        LuaTable cmdCtx = new LuaTable();

        // Player context (nil when run from console / command block)
        // buildContext returns an outer wrapper {player={...}}, so we unwrap the inner sub-table
        // so that ctx.player.tell / ctx.player.name etc. work directly in command handlers.
        if (source.isExecutedByPlayer() && source.getEntity() instanceof ServerPlayerEntity player) {
            LuaTable fullCtx = PlayerEventContext.buildContext(player);
            cmdCtx.set("player", fullCtx.get("player"));
        } else {
            cmdCtx.set("player", LuaNil.NIL);
        }

        // ctx.reply("message") — sends feedback to the command source
        cmdCtx.set("reply", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue msg) {
                source.sendFeedback(() -> Text.literal(msg.checkjstring()), false);
                return LuaNil.NIL;
            }
        });

        cmdCtx.set("commandName", LuaString.valueOf(cmdName));

        try {
            fn.call(cmdCtx);
        } catch (LuaError e) {
            LOGGER.error("[commands] Error in Lua handler for /{}: {}", cmdName, e.getMessage());
            source.sendFeedback(
                    () -> Text.literal("[atomicoffe] /" + cmdName + " error: " + e.getMessage()), false);
        }
        return 1;
    }
}
