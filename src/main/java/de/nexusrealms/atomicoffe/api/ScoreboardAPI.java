package de.nexusrealms.atomicoffe.api;

import de.nexusrealms.atomicoffe.Atomicoffe;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardCriterion;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.ScoreAccess;
import net.minecraft.scoreboard.ScoreHolder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.Text;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;

/**
 * Lua global {@code scoreboard} — objective and score manipulation.
 *
 * <pre>
 *   scoreboard.get(playerName, objective)          → int or nil
 *   scoreboard.set(playerName, objective, value)
 *   scoreboard.add(playerName, objective, delta)   → new value
 *   scoreboard.reset(playerName, objective)
 *   scoreboard.createObjective(name, displayName)  -- type "dummy"
 *   scoreboard.getObjectives()                     → table of objective names
 * </pre>
 */
public class ScoreboardAPI {

    public static void inject(LuaRuntime runtime) {
        LuaTable sb = new LuaTable();

        // scoreboard.get(player, objective) → int or nil
        sb.set("get", new TwoArgFunction() {
            @Override public LuaValue call(LuaValue playerName, LuaValue objective) {
                Scoreboard sc = getScoreboard();
                if (sc == null) return LuaValue.NIL;
                ScoreboardObjective obj = sc.getNullableObjective(objective.checkjstring());
                if (obj == null) return LuaValue.NIL;
                ScoreAccess access = sc.getOrCreateScore(
                        ScoreHolder.fromName(playerName.checkjstring()), obj);
                return LuaValue.valueOf(access.getScore());
            }
        });

        // scoreboard.set(player, objective, value)
        sb.set("set", new ThreeArgFunction() {
            @Override public LuaValue call(LuaValue playerName, LuaValue objective, LuaValue value) {
                Scoreboard sc = getScoreboard();
                if (sc == null) return LuaValue.NIL;
                ScoreboardObjective obj = sc.getNullableObjective(objective.checkjstring());
                if (obj == null) return LuaValue.NIL;
                ScoreAccess access = sc.getOrCreateScore(
                        ScoreHolder.fromName(playerName.checkjstring()), obj);
                access.setScore(value.checkint());
                return LuaValue.NIL;
            }
        });

        // scoreboard.add(player, objective, delta) → new value
        sb.set("add", new ThreeArgFunction() {
            @Override public LuaValue call(LuaValue playerName, LuaValue objective, LuaValue delta) {
                Scoreboard sc = getScoreboard();
                if (sc == null) return LuaValue.ZERO;
                ScoreboardObjective obj = sc.getNullableObjective(objective.checkjstring());
                if (obj == null) return LuaValue.ZERO;
                ScoreAccess access = sc.getOrCreateScore(
                        ScoreHolder.fromName(playerName.checkjstring()), obj);
                int newScore = access.getScore() + delta.checkint();
                access.setScore(newScore);
                return LuaValue.valueOf(newScore);
            }
        });

        // scoreboard.reset(player, objective)
        sb.set("reset", new TwoArgFunction() {
            @Override public LuaValue call(LuaValue playerName, LuaValue objective) {
                Scoreboard sc = getScoreboard();
                if (sc == null) return LuaValue.NIL;
                ScoreboardObjective obj = sc.getNullableObjective(objective.checkjstring());
                if (obj == null) return LuaValue.NIL;
                ScoreAccess access = sc.getOrCreateScore(
                        ScoreHolder.fromName(playerName.checkjstring()), obj);
                access.resetScore();
                return LuaValue.NIL;
            }
        });

        // scoreboard.createObjective(name, displayName)
        sb.set("createObjective", new TwoArgFunction() {
            @Override public LuaValue call(LuaValue name, LuaValue displayName) {
                Scoreboard sc = getScoreboard();
                if (sc == null) return LuaValue.NIL;
                String n = name.checkjstring();
                if (sc.getNullableObjective(n) != null) return LuaValue.NIL; // already exists
                sc.addObjective(n, ScoreboardCriterion.DUMMY,
                        Text.literal(displayName.optjstring(n)),
                        ScoreboardCriterion.RenderType.INTEGER, false, null);
                return LuaValue.NIL;
            }
        });

        // scoreboard.getObjectives() → Lua table [1..n] of names
        sb.set("getObjectives", new ZeroArgFunction() {
            @Override public LuaValue call() {
                Scoreboard sc = getScoreboard();
                LuaTable list = new LuaTable();
                if (sc == null) return list;
                int i = 1;
                for (ScoreboardObjective obj : sc.getObjectives()) {
                    list.set(i++, LuaValue.valueOf(obj.getName()));
                }
                return list;
            }
        });

        runtime.setGlobal("scoreboard", sb);
    }

    private static Scoreboard getScoreboard() {
        MinecraftServer srv = Atomicoffe.currentServer;
        return srv == null ? null : srv.getScoreboard();
    }
}
