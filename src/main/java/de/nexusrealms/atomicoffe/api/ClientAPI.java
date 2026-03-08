package de.nexusrealms.atomicoffe.api;

import de.nexusrealms.atomicoffe.event.LuaEventBus;
import de.nexusrealms.atomicoffe.network.LuaC2SPayload;
import de.nexusrealms.atomicoffe.network.LuaJsonCodec;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import org.luaj.vm2.LuaFunction;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.OneArgFunction;
import org.luaj.vm2.lib.ThreeArgFunction;
import org.luaj.vm2.lib.TwoArgFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Injects the {@code client} global table into a {@link LuaRuntime} running
 * on the client side.
 *
 * <pre>
 *   -- Register a HUD render callback
 *   client.onHudRender(function(e)
 *     -- e.tickDelta is available
 *   end)
 *
 *   -- Register a keybind (GLFW key name, e.g. "KEY_R")
 *   client.registerKeybind("mymod.reload", "KEY_R", function()
 *     client.sendMessage("R pressed!")
 *   end)
 *
 *   -- Send a chat message
 *   client.sendMessage("Hello from Lua!")
 * </pre>
 */
public class ClientAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/client");

    /** S2C channel listeners: channel → list of Lua handlers. Cleared on F3+T reload. */
    private static final Map<String, List<LuaFunction>> s2cListeners = new HashMap<>();

    /**
     * Key bindings can only be registered once with Fabric — attempting to re-register
     * the same translation key throws an IllegalArgumentException.  We cache them here
     * so that F3+T script reloads only swap the callback, not the binding itself.
     */
    private static final Map<String, KeyBinding>  registeredKeybinds   = new HashMap<>();
    private static final Map<String, LuaFunction> keybindCallbacks      = new HashMap<>();

    private ClientAPI() {}

    /**
     * Called by the Fabric S2C receiver to dispatch an incoming server packet to
     * any Lua handlers that registered via {@code client.network.onReceiveFromServer}.
     */
    public static void handleS2CPacket(String channel, String json) {
        List<LuaFunction> handlers = s2cListeners.get(channel);
        if (handlers == null || handlers.isEmpty()) return;
        LuaTable data = LuaJsonCodec.decode(json);
        for (LuaFunction fn : handlers) {
            try {
                fn.call(data);
            } catch (Exception e) {
                LOGGER.error("[Lua] client.network.onReceiveFromServer('{}') error: {}", channel, e.getMessage(), e);
            }
        }
    }

    /** Wipe all S2C listeners. Called when client scripts reload (F3+T). */
    public static void clearListeners() {
        s2cListeners.clear();
    }

    /**
     * Build and inject the {@code client} global table.
     *
     * @param runtime the client-side {@link LuaRuntime} to inject into
     */
    public static void inject(LuaRuntime runtime) {
        // Clear old S2C listeners from the previous load cycle
        clearListeners();

        LuaEventBus bus = runtime.getEventBus();
        LuaTable clientTable = new LuaTable();

        // ------------------------------------------------------------------
        // client.onHudRender(fn)  – registered listener fires each HUD frame
        // ------------------------------------------------------------------
        List<LuaFunction> hudCallbacks = new ArrayList<>();
        clientTable.set("onHudRender", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue fn) {
                if (!fn.isfunction()) {
                    LOGGER.warn("[Lua] client.onHudRender: expected a function argument");
                    return LuaValue.NIL;
                }
                hudCallbacks.add((LuaFunction) fn);
                return LuaValue.NIL;
            }
        });

        HudRenderCallback.EVENT.register((drawContext, renderTickCounter) -> {
            if (hudCallbacks.isEmpty()) return;
            MinecraftClient mc = MinecraftClient.getInstance();
            int sw = mc.getWindow().getScaledWidth();
            int sh = mc.getWindow().getScaledHeight();

            LuaTable ctx = buildHudContext(drawContext, mc, sw, sh,
                    renderTickCounter.getTickProgress(true));

            for (LuaFunction fn : hudCallbacks) {
                try {
                    fn.call(ctx);
                } catch (Exception e) {
                    LOGGER.error("[Lua] HUD render callback error: {}", e.getMessage());
                }
            }
        });

        // ------------------------------------------------------------------
        // client.registerKeybind(id, key, fn)
        // ------------------------------------------------------------------
        clientTable.set("registerKeybind", new ThreeArgFunction() {
            @Override
            public LuaValue call(LuaValue idVal, LuaValue keyVal, LuaValue fnVal) {
                if (!fnVal.isfunction()) {
                    LOGGER.warn("[Lua] client.registerKeybind: third argument must be a function");
                    return LuaValue.NIL;
                }

                String bindId  = idVal.tojstring();
                // GLFW constants are named GLFW_KEY_G, GLFW_KEY_ESCAPE, etc.
                // Accept bare letters ("G"), KEY_ prefix ("KEY_G"), or full ("GLFW_KEY_G").
                String keyName = keyVal.tojstring().toUpperCase();
                if (!keyName.startsWith("GLFW_KEY_")) {
                    if (keyName.startsWith("KEY_")) keyName = "GLFW_" + keyName;
                    else keyName = "GLFW_KEY_" + keyName;
                }

                int glfwKey;
                try {
                    glfwKey = GLFW.class.getField(keyName).getInt(null);
                } catch (NoSuchFieldException | IllegalAccessException ex) {
                    LOGGER.warn("[Lua] client.registerKeybind: unknown key '{}' (tried GLFW field '{}')",
                            keyVal.tojstring(), keyName);
                    return LuaValue.NIL;
                }

                LuaFunction fn = (LuaFunction) fnVal;

                if (registeredKeybinds.containsKey(bindId)) {
                    // Already registered — just swap the callback for the new reload cycle
                    keybindCallbacks.put(bindId, fn);
                    LOGGER.info("[Lua] Re-bound keybind '{}' (reuse existing binding)", bindId);
                } else {
                    // First-time registration
                    KeyBinding kb = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                            "key." + bindId,
                            InputUtil.Type.KEYSYM,
                            glfwKey,
                            KeyBinding.Category.MISC
                    ));
                    registeredKeybinds.put(bindId, kb);
                    keybindCallbacks.put(bindId, fn);

                    // Tick listener reads the *current* callback from the map, so reloads work
                    ClientTickEvents.END_CLIENT_TICK.register(client -> {
                        while (kb.wasPressed()) {
                            LuaFunction current = keybindCallbacks.get(bindId);
                            if (current == null) return;
                            try {
                                current.call();
                            } catch (Exception e) {
                                LOGGER.error("[Lua] Keybind '{}' callback error: {}", bindId, e.getMessage());
                            }
                        }
                    });
                    LOGGER.info("[Lua] Registered keybind '{}'", bindId);
                }
                return LuaValue.NIL;
            }
        });

        // ------------------------------------------------------------------
        // client.sendMessage(text)
        // ------------------------------------------------------------------
        clientTable.set("sendMessage", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue msg) {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc.player != null) {
                    mc.player.sendMessage(Text.literal(msg.tojstring()), false);
                }
                return LuaValue.NIL;
            }
        });

        // ------------------------------------------------------------------
        // client.player  (live accessor table)
        // ------------------------------------------------------------------
        clientTable.set("getPlayer", new org.luaj.vm2.lib.ZeroArgFunction() {
            @Override
            public LuaValue call() {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc.player == null) return LuaValue.NIL;
                LuaTable p = new LuaTable();
                p.set("name", LuaValue.valueOf(mc.player.getName().getString()));
                // Flat x/y/z so scripts can do p.x, p.y, p.z directly
                p.set("x", LuaValue.valueOf(mc.player.getX()));
                p.set("y", LuaValue.valueOf(mc.player.getY()));
                p.set("z", LuaValue.valueOf(mc.player.getZ()));
                // Nested pos table for backward compatibility
                LuaTable pos = new LuaTable();
                pos.set("x", LuaValue.valueOf(mc.player.getX()));
                pos.set("y", LuaValue.valueOf(mc.player.getY()));
                pos.set("z", LuaValue.valueOf(mc.player.getZ()));
                p.set("pos", pos);
                // Held item identifier
                net.minecraft.item.ItemStack held = mc.player.getMainHandStack();
                String heldId = held.isEmpty() ? "minecraft:air"
                        : net.minecraft.registry.Registries.ITEM.getId(held.getItem()).toString();
                p.set("mainHandItem", LuaValue.valueOf(heldId));
                return p;
            }
        });

        // ------------------------------------------------------------------
        // client.network  — client↔server packet API
        // ------------------------------------------------------------------
        LuaTable networkTable = new LuaTable();

        // client.network.sendToServer(channel, dataTable)
        networkTable.set("sendToServer", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue channelVal, LuaValue dataVal) {
                String channel = channelVal.checkjstring();
                LuaTable data  = dataVal.istable() ? (LuaTable) dataVal : new LuaTable();
                String json    = LuaJsonCodec.encode(data);
                ClientPlayNetworking.send(new LuaC2SPayload(channel, json));
                return LuaValue.NIL;
            }
        });

        // client.network.onReceiveFromServer(channel, function(data) ... end)
        networkTable.set("onReceiveFromServer", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue channelVal, LuaValue fnVal) {
                if (!fnVal.isfunction()) {
                    LOGGER.warn("[Lua] client.network.onReceiveFromServer: second arg must be a function");
                    return LuaValue.NIL;
                }
                String channel = channelVal.checkjstring();
                s2cListeners.computeIfAbsent(channel, k -> new ArrayList<>())
                        .add((LuaFunction) fnVal);
                return LuaValue.NIL;
            }
        });

        clientTable.set("network", networkTable);

        runtime.setGlobal("client", clientTable);
    }

    // -----------------------------------------------------------------------
    // HUD draw context builder
    // -----------------------------------------------------------------------

    /**
     * Builds the Lua table passed to every {@code client.onHudRender} callback.
     *
     * <h3>Available fields and methods:</h3>
     * <pre>
     *   e.screenWidth              → int   (scaled GUI width in px)
     *   e.screenHeight             → int   (scaled GUI height in px)
     *   e.tickDelta                → float
     *
     *   e.drawRect(x, y, w, h, argbColor)
     *       Filled rectangle. argbColor is 0xAARRGGBB (e.g. 0xFF_FF0000 = opaque red).
     *       Alpha < 0xFF will blend if the GPU blend state allows it.
     *
     *   e.drawText(text, x, y, rgbColor)
     *       Draw text with shadow.  rgbColor is 0xRRGGBB (alpha ignored / always opaque).
     *
     *   e.drawTextCentered(text, centerX, y, rgbColor)
     *       Draw text centred on centerX.
     *
     *   e.drawOverlay(argbColor)
     *       Fill the entire screen with a tinted overlay — useful for blood-drain vignettes.
     * </pre>
     */
    private static LuaTable buildHudContext(DrawContext dc, MinecraftClient mc,
                                             int sw, int sh, float tickDelta) {
        LuaTable ctx = new LuaTable();

        ctx.set("screenWidth",  LuaValue.valueOf(sw));
        ctx.set("screenHeight", LuaValue.valueOf(sh));
        ctx.set("tickDelta",    LuaValue.valueOf((double) tickDelta));

        // e.drawRect(x, y, w, h, argbColor)
        ctx.set("drawRect", new org.luaj.vm2.lib.VarArgFunction() {
            @Override
            public org.luaj.vm2.Varargs invoke(org.luaj.vm2.Varargs args) {
                int x = args.checkint(1);
                int y = args.checkint(2);
                int w = args.checkint(3);
                int h = args.checkint(4);
                int color = args.checkint(5);
                dc.fill(x, y, x + w, y + h, color);
                return LuaValue.NIL;
            }
        });

        // e.drawText(text, x, y, rgbColor)
        ctx.set("drawText", new org.luaj.vm2.lib.VarArgFunction() {
            @Override
            public org.luaj.vm2.Varargs invoke(org.luaj.vm2.Varargs args) {
                String text  = args.checkjstring(1);
                int x        = args.checkint(2);
                int y        = args.checkint(3);
                int color    = args.optint(4, 0xFFFFFF);
                dc.drawTextWithShadow(mc.textRenderer, text, x, y, color);
                return LuaValue.NIL;
            }
        });

        // e.drawTextCentered(text, centerX, y, rgbColor)
        ctx.set("drawTextCentered", new org.luaj.vm2.lib.VarArgFunction() {
            @Override
            public org.luaj.vm2.Varargs invoke(org.luaj.vm2.Varargs args) {
                String text  = args.checkjstring(1);
                int cx       = args.checkint(2);
                int y        = args.checkint(3);
                int color    = args.optint(4, 0xFFFFFF);
                dc.drawCenteredTextWithShadow(mc.textRenderer, text, cx, y, color);
                return LuaValue.NIL;
            }
        });

        // e.drawOverlay(argbColor)  — full-screen tinted overlay
        ctx.set("drawOverlay", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue colorVal) {
                int color = colorVal.checkint();
                dc.fill(0, 0, sw, sh, color);
                return LuaValue.NIL;
            }
        });

        return ctx;
    }
}
