package de.nexusrealms.atomicoffe.api;

import de.nexusrealms.atomicoffe.event.PlayerEventContext;
import de.nexusrealms.atomicoffe.network.LuaC2SPayload;
import de.nexusrealms.atomicoffe.network.LuaJsonCodec;
import de.nexusrealms.atomicoffe.network.LuaS2CPayload;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Server-side Lua global {@code network} — send packets to players and receive
 * packets from clients.
 *
 * <pre>
 *   -- Send a custom packet to a single player (SERVER phase)
 *   network.sendToPlayer(player, "myplugin:update", { score = 42, level = 3 })
 *
 *   -- Send to every online player
 *   network.sendToAll("myplugin:broadcast", { message = "Hello!" })
 *
 *   -- React when a client sends a packet to the server
 *   network.onReceive("myplugin:action", function(player, data)
 *     print(player.name .. " sent action: " .. tostring(data.type))
 *   end)
 * </pre>
 *
 * <p>Both directions use the {@code atomicoffe:lua_s2c} / {@code atomicoffe:lua_c2s}
 * channels with a JSON-encoded payload.  The {@code channel} string inside the
 * payload allows scripts to multiplex many logical channels over these two
 * low-level channels.
 *
 * <p>Call {@link #registerPayloadTypes()} exactly once from
 * {@code Atomicoffe.onInitialize()} to register the payload types with Fabric.
 */
public class NetworkAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/network");

    /**
     * Persistent server-side C2S listeners: channel → list of handlers.
     * Cleared and re-populated on {@code /atomicoffe reload server}.
     */
    private static final Map<String, List<LuaFunction>> c2sListeners = new HashMap<>();

    private NetworkAPI() {}

    // -----------------------------------------------------------------------
    // One-time setup (call from Atomicoffe.onInitialize)
    // -----------------------------------------------------------------------

    /**
     * Register the {@code atomicoffe:lua_s2c} and {@code atomicoffe:lua_c2s}
     * payload types with Fabric's {@link PayloadTypeRegistry}, and install the
     * server-side C2S receiver.  Must be invoked exactly once during mod init.
     */
    public static void registerPayloadTypes() {
        PayloadTypeRegistry.playS2C().register(LuaS2CPayload.ID, LuaS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(LuaC2SPayload.ID, LuaC2SPayload.CODEC);

        // Global C2S receiver: decode the channel and dispatch to Lua listeners
        ServerPlayNetworking.registerGlobalReceiver(LuaC2SPayload.ID,
                (payload, ctx) -> {
                    String channel = payload.channel();
                    LuaTable data = LuaJsonCodec.decode(payload.json());

                    List<LuaFunction> handlers = c2sListeners.get(channel);
                    if (handlers == null || handlers.isEmpty()) return;

                    LuaTable playerCtx = PlayerEventContext.buildContext(ctx.player()).get("player").checktable();
                    for (LuaFunction fn : handlers) {
                        try {
                            fn.call(playerCtx, data);
                        } catch (Exception e) {
                            LOGGER.error("[Lua] network.onReceive('{}') error: {}", channel, e.getMessage(), e);
                        }
                    }
                });
    }

    /** Wipe all server-side channel listeners.  Called on script reload. */
    public static void clearListeners() {
        c2sListeners.clear();
    }

    // -----------------------------------------------------------------------
    // Lua API injection
    // -----------------------------------------------------------------------

    public static void inject(LuaRuntime runtime) {
        LuaTable net = new LuaTable();

        // network.sendToPlayer(player, channel, dataTable)
        net.set("sendToPlayer", new ThreeArgFunction() {
            @Override
            public LuaValue call(LuaValue playerVal, LuaValue channelVal, LuaValue dataVal) {
                if (!(playerVal instanceof LuaTable playerTable)) {
                    LOGGER.warn("[Lua] network.sendToPlayer: first argument must be a player table");
                    return LuaValue.NIL;
                }
                String uuidStr  = playerTable.get("uuid").tojstring();
                String channel  = channelVal.checkjstring();
                LuaTable data   = dataVal.istable() ? (LuaTable) dataVal : new LuaTable();
                String json     = LuaJsonCodec.encode(data);

                ServerPlayerEntity player = resolvePlayer(uuidStr);
                if (player == null) {
                    LOGGER.warn("[Lua] network.sendToPlayer: player not found (uuid={})", uuidStr);
                    return LuaValue.NIL;
                }
                ServerPlayNetworking.send(player, new LuaS2CPayload(channel, json));
                return LuaValue.NIL;
            }
        });

        // network.sendToAll(channel, dataTable)
        net.set("sendToAll", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue channelVal, LuaValue dataVal) {
                String channel = channelVal.checkjstring();
                LuaTable data  = dataVal.istable() ? (LuaTable) dataVal : new LuaTable();
                String json    = LuaJsonCodec.encode(data);

                de.nexusrealms.atomicoffe.Atomicoffe.currentServer
                        .getPlayerManager()
                        .getPlayerList()
                        .forEach(p -> ServerPlayNetworking.send(p, new LuaS2CPayload(channel, json)));
                return LuaValue.NIL;
            }
        });

        // network.onReceive(channel, function(player, data) ... end)
        net.set("onReceive", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue channelVal, LuaValue fnVal) {
                if (!fnVal.isfunction()) {
                    LOGGER.warn("[Lua] network.onReceive: second argument must be a function");
                    return LuaValue.NIL;
                }
                String channel = channelVal.checkjstring();
                c2sListeners.computeIfAbsent(channel, k -> new ArrayList<>())
                        .add((LuaFunction) fnVal);
                return LuaValue.NIL;
            }
        });

        runtime.setGlobal("network", net);
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private static ServerPlayerEntity resolvePlayer(String uuid) {
        de.nexusrealms.atomicoffe.Atomicoffe server = null;
        var srv = de.nexusrealms.atomicoffe.Atomicoffe.currentServer;
        if (srv == null) return null;
        try {
            java.util.UUID id = java.util.UUID.fromString(uuid);
            return srv.getPlayerManager().getPlayer(id);
        } catch (IllegalArgumentException ignored) {
            return srv.getPlayerManager().getPlayer(uuid);
        }
    }
}
