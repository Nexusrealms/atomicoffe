package de.nexusrealms.atomicoffe.api;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import de.nexusrealms.atomicoffe.event.LuaEventBus;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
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
import java.util.List;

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

    private ClientAPI() {}

    /**
     * Build and inject the {@code client} global table.
     *
     * @param runtime the client-side {@link LuaRuntime} to inject into
     */
    public static void inject(LuaRuntime runtime) {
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
            if (!hudCallbacks.isEmpty()) {
                LuaTable ctx = new LuaTable();
                ctx.set("tickDelta", LuaValue.valueOf((double) renderTickCounter.getTickProgress(true)));
                for (LuaFunction fn : hudCallbacks) {
                    try {
                        fn.call(ctx);
                    } catch (Exception e) {
                        LOGGER.error("[Lua] HUD render callback error: {}", e.getMessage());
                    }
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

                KeyBinding kb = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                        "key." + bindId,
                        InputUtil.Type.KEYSYM,
                        glfwKey,
                        KeyBinding.Category.MISC
                ));

                LuaFunction fn = (LuaFunction) fnVal;
                ClientTickEvents.END_CLIENT_TICK.register(client -> {
                    while (kb.wasPressed()) {
                        try {
                            fn.call();
                        } catch (Exception e) {
                            LOGGER.error("[Lua] Keybind '{}' callback error: {}", bindId, e.getMessage());
                        }
                    }
                });

                LOGGER.info("[Lua] Registered keybind '{}'", bindId);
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

        runtime.setGlobal("client", clientTable);
    }
}
