package de.nexusrealms.atomicoffe.api;

import de.nexusrealms.atomicoffe.Atomicoffe;
import de.nexusrealms.atomicoffe.event.PlayerEventContext;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.world.Difficulty;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;

/**
 * Lua global {@code server} — server-level queries and actions.
 *
 * <pre>
 *   server.broadcast(message)
 *   server.getPlayers()            → table of player context tables
 *   server.getPlayer(name)         → player context table or nil
 *   server.getPlayerCount()        → int
 *   server.runCommand(cmd)         → int (return code)
 *   server.getDifficulty()         → "peaceful"|"easy"|"normal"|"hard"
 *   server.setDifficulty(name)
 *   server.setWeather(type)        → "clear"|"rain"|"thunder"
 *   server.getMotd()               → string
 *   server.getTps()                → number (20.0 max)
 * </pre>
 */
public class ServerAPI {

    public static void inject(LuaRuntime runtime) {
        LuaTable server = new LuaTable();

        // server.broadcast(msg)
        server.set("broadcast", new OneArgFunction() {
            @Override public LuaValue call(LuaValue msg) {
                MinecraftServer srv = Atomicoffe.currentServer;
                if (srv != null) {
                    srv.getPlayerManager().broadcast(Text.literal(msg.tojstring()), false);
                }
                return LuaValue.NIL;
            }
        });

        // server.getPlayers() → table indexed 1..n, each entry is a player context table
        server.set("getPlayers", new ZeroArgFunction() {
            @Override public LuaValue call() {
                MinecraftServer srv = Atomicoffe.currentServer;
                LuaTable list = new LuaTable();
                if (srv == null) return list;
                int i = 1;
                for (ServerPlayerEntity p : srv.getPlayerManager().getPlayerList()) {
                    list.set(i++, PlayerEventContext.buildContext(p).get("player"));
                }
                return list;
            }
        });

        // server.getPlayer(name) → player context or nil
        server.set("getPlayer", new OneArgFunction() {
            @Override public LuaValue call(LuaValue name) {
                MinecraftServer srv = Atomicoffe.currentServer;
                if (srv == null) return LuaValue.NIL;
                ServerPlayerEntity p = srv.getPlayerManager().getPlayer(name.checkjstring());
                if (p == null) return LuaValue.NIL;
                return PlayerEventContext.buildContext(p).get("player");
            }
        });

        // server.getPlayerCount() → int
        server.set("getPlayerCount", new ZeroArgFunction() {
            @Override public LuaValue call() {
                MinecraftServer srv = Atomicoffe.currentServer;
                if (srv == null) return LuaValue.ZERO;
                return LuaValue.valueOf(srv.getPlayerManager().getCurrentPlayerCount());
            }
        });

        // server.runCommand(cmd) — executes a command as the server
        server.set("runCommand", new OneArgFunction() {
            @Override public LuaValue call(LuaValue cmd) {
                MinecraftServer srv = Atomicoffe.currentServer;
                if (srv == null) return LuaValue.ZERO;
                try {
                    srv.getCommandManager().parseAndExecute(
                            srv.getCommandSource(), cmd.checkjstring());
                } catch (Exception e) {
                    Atomicoffe.LOGGER.warn("[ServerAPI] runCommand error: {}", e.getMessage());
                }
                return LuaValue.ZERO;
            }
        });

        // server.getDifficulty() → string
        server.set("getDifficulty", new ZeroArgFunction() {
            @Override public LuaValue call() {
                MinecraftServer srv = Atomicoffe.currentServer;
                if (srv == null) return LuaValue.valueOf("normal");
                return LuaValue.valueOf(srv.getSaveProperties().getDifficulty().asString());
            }
        });

        // server.setDifficulty(name)
        server.set("setDifficulty", new OneArgFunction() {
            @Override public LuaValue call(LuaValue name) {
                MinecraftServer srv = Atomicoffe.currentServer;
                if (srv == null) return LuaValue.NIL;
                Difficulty diff = switch (name.checkjstring().toLowerCase()) {
                    case "peaceful" -> Difficulty.PEACEFUL;
                    case "easy"     -> Difficulty.EASY;
                    case "hard"     -> Difficulty.HARD;
                    default         -> Difficulty.NORMAL;
                };
                srv.setDifficulty(diff, true);
                return LuaValue.NIL;
            }
        });

        // server.setWeather(type) — "clear" | "rain" | "thunder"
        server.set("setWeather", new OneArgFunction() {
            @Override public LuaValue call(LuaValue type) {
                MinecraftServer srv = Atomicoffe.currentServer;
                if (srv == null) return LuaValue.NIL;
                // Manipulate the overworld's gamerules / weather state
                net.minecraft.server.world.ServerWorld overworld = srv.getOverworld();
                switch (type.checkjstring().toLowerCase()) {
                    case "clear" -> overworld.setWeather(6000, 0, false, false);
                    case "thunder" -> overworld.setWeather(0, 12000, true, true);
                    default -> overworld.setWeather(0, 12000, true, false); // rain
                }
                return LuaValue.NIL;
            }
        });

        // server.getMotd() → string
        server.set("getMotd", new ZeroArgFunction() {
            @Override public LuaValue call() {
                MinecraftServer srv = Atomicoffe.currentServer;
                if (srv == null) return LuaValue.valueOf("");
                return LuaValue.valueOf(srv.getServerMotd());
            }
        });

        // server.getTps() → number (best-effort last tick ms → TPS)
        server.set("getTps", new ZeroArgFunction() {
            @Override public LuaValue call() {
                MinecraftServer srv = Atomicoffe.currentServer;
                if (srv == null) return LuaValue.valueOf(20.0);
                // getAverageTickTime() returns average ms per tick
                double avgMs = srv.getAverageTickTime();
                if (avgMs <= 0) return LuaValue.valueOf(20.0);
                double tps = Math.min(20.0, 1000.0 / avgMs);
                return LuaValue.valueOf(tps);
            }
        });

        runtime.setGlobal("server", server);
    }
}
