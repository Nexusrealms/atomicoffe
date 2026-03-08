package de.nexusrealms.atomicoffe.api;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lua global {@code CreativeTab} (STARTUP phase) — create custom creative
 * inventory tabs and add items to existing vanilla tabs.
 *
 * <pre>
 *   -- Create a brand-new tab
 *   CreativeTab.create("mymod:tools", {
 *     icon  = "mymod:cool_sword",          -- item shown as the tab icon
 *     label = "My Tools",                   -- display name
 *     items = { "mymod:cool_sword", "mymod:cool_pickaxe" }
 *   })
 *
 *   -- Add items to an existing vanilla tab
 *   CreativeTab.addToTab("minecraft:combat", {
 *     "mymod:cool_sword",
 *     "mymod:cool_shield",
 *   })
 * </pre>
 *
 * <p>Cannot be hot-reloaded — requires a full game restart.
 */
public class CreativeTabAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/creative-tabs");

    private CreativeTabAPI() {}

    public static void inject(LuaRuntime runtime) {
        LuaTable t = new LuaTable();

        // CreativeTab.create(id, settingsTable)
        t.set("create", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue idVal, LuaValue settingsVal) {
                String idStr = idVal.isstring() ? idVal.tojstring() : null;
                if (idStr == null) {
                    LOGGER.warn("[Lua] CreativeTab.create: first arg must be a string identifier");
                    return LuaValue.NIL;
                }
                Identifier id = Identifier.tryParse(idStr);
                if (id == null) {
                    LOGGER.warn("[Lua] CreativeTab.create: invalid identifier '{}'", idStr);
                    return LuaValue.NIL;
                }

                String iconStr = idStr; // fallback
                String label   = id.getPath();
                LuaTable itemsTable = null;

                if (settingsVal.istable()) {
                    LuaTable st = (LuaTable) settingsVal;
                    LuaValue iconVal = st.get("icon");
                    if (!iconVal.isnil()) iconStr = iconVal.tojstring();
                    LuaValue labelVal = st.get("label");
                    if (!labelVal.isnil()) label = labelVal.tojstring();
                    LuaValue itemsVal = st.get("items");
                    if (itemsVal.istable()) itemsTable = (LuaTable) itemsVal;
                }

                final String finalIconStr  = iconStr;
                final String finalLabel    = label;
                final LuaTable finalItems  = itemsTable;

                try {
                    RegistryKey<ItemGroup> key = RegistryKey.of(Registries.ITEM_GROUP.getKey(), id);
                    ItemGroup group = FabricItemGroup.builder()
                            .icon(() -> {
                                Identifier iconId = Identifier.tryParse(finalIconStr);
                                if (iconId != null) {
                                    Item icon = Registries.ITEM.get(iconId);
                                    if (icon != net.minecraft.item.Items.AIR) return new ItemStack(icon);
                                }
                                return new ItemStack(net.minecraft.item.Items.BARRIER);
                            })
                            .displayName(Text.literal(finalLabel))
                            .entries((ctx, entries) -> {
                                if (finalItems == null) return;
                                for (int i = 1; i <= finalItems.length(); i++) {
                                    Identifier itemId = Identifier.tryParse(finalItems.get(i).tojstring());
                                    if (itemId == null) continue;
                                    Item item = Registries.ITEM.get(itemId);
                                    if (item != net.minecraft.item.Items.AIR) entries.add(item);
                                }
                            })
                            .build();
                    Registry.register(Registries.ITEM_GROUP, key, group);
                    LOGGER.info("[Lua] Registered creative tab: {}", id);
                } catch (Exception e) {
                    LOGGER.error("[Lua] Failed to create creative tab '{}': {}", idStr, e.getMessage(), e);
                }
                return LuaValue.NIL;
            }
        });

        // CreativeTab.addToTab(vanillaTabId, itemsTable)
        t.set("addToTab", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue tabIdVal, LuaValue itemsVal) {
                String tabIdStr = tabIdVal.checkjstring();
                if (!itemsVal.istable()) {
                    LOGGER.warn("[Lua] CreativeTab.addToTab: second arg must be a table");
                    return LuaValue.NIL;
                }
                LuaTable itemsTable = (LuaTable) itemsVal;

                Identifier tabId = Identifier.tryParse(tabIdStr);
                if (tabId == null) {
                    LOGGER.warn("[Lua] CreativeTab.addToTab: invalid tab id '{}'", tabIdStr);
                    return LuaValue.NIL;
                }

                RegistryKey<ItemGroup> tabKey = RegistryKey.of(Registries.ITEM_GROUP.getKey(), tabId);
                ItemGroupEvents.modifyEntriesEvent(tabKey).register(entries -> {
                    for (int i = 1; i <= itemsTable.length(); i++) {
                        Identifier itemId = Identifier.tryParse(itemsTable.get(i).tojstring());
                        if (itemId == null) continue;
                        Item item = Registries.ITEM.get(itemId);
                        if (item != net.minecraft.item.Items.AIR) entries.add(item);
                    }
                });
                LOGGER.info("[Lua] Queued {} item(s) for tab '{}'", itemsTable.length(), tabIdStr);
                return LuaValue.NIL;
            }
        });

        runtime.setGlobal("CreativeTab", t);
    }
}
