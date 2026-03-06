package de.nexusrealms.atomicoffe.api;

import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.TwoArgFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lets Lua scripts register new items during the STARTUP phase.
 *
 * <pre>
 *   onEvent("item.registry", function(e)
 *     e.create("mymod:ruby", {maxCount=64})
 *   end)
 * </pre>
 *
 * <p><b>Note:</b> item registration <em>cannot</em> be hot-reloaded.  If a
 * startup script changes item registrations a full game restart is required.
 */
public class ItemRegistryAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/items");

    private ItemRegistryAPI() {}

    /**
     * Build the Lua table passed as the context to the {@code "item.registry"} event.
     */
    public static LuaTable buildLuaTable() {
        LuaTable t = new LuaTable();

        // e.create(id, settings_table)
        t.set("create", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue idVal, LuaValue settingsVal) {
                String idStr = idVal.isstring() ? idVal.tojstring() : null;
                if (idStr == null) {
                    LOGGER.warn("[Lua] item.create: first argument must be a string identifier");
                    return LuaValue.NIL;
                }

                Identifier id = Identifier.tryParse(idStr);
                if (id == null) {
                    LOGGER.warn("[Lua] item.create: invalid identifier '{}'", idStr);
                    return LuaValue.NIL;
                }

                // Parse optional settings table
                Item.Settings settings = new Item.Settings();
                if (settingsVal.istable()) {
                    LuaTable st = (LuaTable) settingsVal;
                    LuaValue maxCount = st.get("maxCount");
                    if (!maxCount.isnil()) {
                        settings.maxCount(maxCount.toint());
                    }
                    LuaValue maxDamage = st.get("maxDamage");
                    if (!maxDamage.isnil()) {
                        settings.maxDamage(maxDamage.toint());
                    }
                    LuaValue fireproof = st.get("fireproof");
                    if (!fireproof.isnil() && fireproof.toboolean()) {
                        settings.fireproof();
                    }
                }

                try {
                    RegistryKey<Item> key = RegistryKey.of(Registries.ITEM.getKey(), id);
                    settings.registryKey(key);
                    Item item = new Item(settings);
                    Registry.register(Registries.ITEM, id, item);
                    LOGGER.info("[Lua] Registered item: {}", id);
                } catch (Exception e) {
                    LOGGER.error("[Lua] Failed to register item '{}': {}", idStr, e.getMessage(), e);
                }
                return LuaValue.NIL;
            }
        });

        return t;
    }
}
