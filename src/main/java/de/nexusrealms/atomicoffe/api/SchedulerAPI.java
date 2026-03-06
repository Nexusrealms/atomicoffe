package de.nexusrealms.atomicoffe.api;

import de.nexusrealms.atomicoffe.script.LuaRuntime;
import net.minecraft.server.MinecraftServer;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lua global {@code schedule} — tick-based task scheduling.
 *
 * <pre>
 *   schedule.after(ticks, function)          -- run once after N ticks
 *   schedule.every(ticks, function) → id     -- run every N server ticks
 *   schedule.cancel(id)                      -- stop a repeating task
 *   schedule.clear()                         -- cancel all pending tasks
 * </pre>
 */
public class SchedulerAPI {

    // ── Internal task models ─────────────────────────────────────────────────

    private record OneshotTask(long fireAtTick, LuaFunction fn) {}

    private static class RepeatingTask {
        final int interval;
        final LuaFunction fn;
        long nextFireTick;

        RepeatingTask(int interval, long currentTick, LuaFunction fn) {
            this.interval = interval;
            this.fn = fn;
            this.nextFireTick = currentTick + interval;
        }
    }

    // ── State ────────────────────────────────────────────────────────────────

    private static final List<OneshotTask>              pending    = new CopyOnWriteArrayList<>();
    private static final Map<Integer, RepeatingTask>    repeating  = new ConcurrentHashMap<>();
    private static final AtomicInteger                  nextId     = new AtomicInteger(1);

    private static volatile long serverTick = 0L;

    // ── Server tick hook (call this from Atomicoffe.java) ────────────────────

    /** Called every server tick from {@code ServerTickEvents.END_SERVER_TICK}. */
    public static void tickServer(MinecraftServer server) {
        serverTick++;
        long now = serverTick;

        // One-shot tasks
        List<OneshotTask> fired = new ArrayList<>();
        for (OneshotTask task : pending) {
            if (now >= task.fireAtTick()) {
                fired.add(task);
                try { task.fn().call(); } catch (Exception e) {
                    de.nexusrealms.atomicoffe.Atomicoffe.LOGGER.warn("[Scheduler] one-shot error: {}", e.getMessage());
                }
            }
        }
        pending.removeAll(fired);

        // Repeating tasks
        for (RepeatingTask task : repeating.values()) {
            if (now >= task.nextFireTick) {
                task.nextFireTick = now + task.interval;
                try { task.fn.call(); } catch (Exception e) {
                    de.nexusrealms.atomicoffe.Atomicoffe.LOGGER.warn("[Scheduler] repeating error: {}", e.getMessage());
                }
            }
        }
    }

    /** Remove all scheduled tasks — called on /atomicoffe reload. */
    public static void clearAll() {
        pending.clear();
        repeating.clear();
        serverTick = 0L;
    }

    // ── Lua injection ────────────────────────────────────────────────────────

    public static void inject(LuaRuntime runtime) {
        LuaTable sched = new LuaTable();

        // schedule.after(ticks, fn)
        sched.set("after", new TwoArgFunction() {
            @Override public LuaValue call(LuaValue ticks, LuaValue fn) {
                if (!(fn instanceof LuaFunction lf)) {
                    throw new LuaError("schedule.after: second argument must be a function");
                }
                long fireAt = serverTick + ticks.checkint();
                pending.add(new OneshotTask(fireAt, lf));
                return LuaValue.NIL;
            }
        });

        // schedule.every(ticks, fn) → id
        sched.set("every", new TwoArgFunction() {
            @Override public LuaValue call(LuaValue ticks, LuaValue fn) {
                if (!(fn instanceof LuaFunction lf)) {
                    throw new LuaError("schedule.every: second argument must be a function");
                }
                int id = nextId.getAndIncrement();
                repeating.put(id, new RepeatingTask(ticks.checkint(), serverTick, lf));
                return LuaValue.valueOf(id);
            }
        });

        // schedule.cancel(id)
        sched.set("cancel", new OneArgFunction() {
            @Override public LuaValue call(LuaValue id) {
                repeating.remove(id.checkint());
                return LuaValue.NIL;
            }
        });

        // schedule.clear()
        sched.set("clear", new ZeroArgFunction() {
            @Override public LuaValue call() {
                clearAll();
                return LuaValue.NIL;
            }
        });

        runtime.setGlobal("schedule", sched);
    }
}
