package de.nexusrealms.atomicoffe.api;

import de.nexusrealms.atomicoffe.event.LuaEventBus;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import net.fabricmc.fabric.api.loot.v3.FabricLootTableBuilder;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.item.Item;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.entry.ItemEntry;
import net.minecraft.loot.entry.LootPoolEntry;
import net.minecraft.loot.function.LootFunction;
import net.minecraft.loot.provider.number.ConstantLootNumberProvider;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;
import net.minecraft.util.context.ContextType;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.*;

/**
 * Allows Lua scripts to modify loot tables using the Fabric Loot API v3.
 *
 * <h3>Architecture</h3>
 * <ul>
 *   <li>{@link LootTableEvents#REPLACE} fires first. If {@code loot.removeDrop}
 *       rules are registered for that table, the table is rebuilt via reflection
 *       to exclude pools that contain only prohibited items.</li>
 *   <li>{@link LootTableEvents#MODIFY} fires second. The Lua event
 *       {@code loot.modify} is fired so scripts can add new drops.</li>
 * </ul>
 *
 * <h3>Lua API (global {@code loot}):</h3>
 * <pre>
 *   -- Pre-register pools to remove (call at script load time; reloaded on /atomicoffe reload):
 *   loot.removeDrop("minecraft:blocks/stone", "minecraft:cobblestone")
 *
 *   -- Add drops (fires on every loot-table reload, including /reload):
 *   onEvent("loot.modify", function(e)
 *     if e.tableId == "minecraft:blocks/stone" then
 *       e.addDrop("minecraft:diamond", 1)
 *     end
 *   end)
 *
 *   -- Convenience wrapper for a single table:
 *   loot.modifyTable("minecraft:blocks/coal_ore", function(e)
 *     e.addDrop("minecraft:emerald", 1)
 *   end)
 * </pre>
 *
 * <p>Note: loot tables load <em>before</em> {@code server_scripts/} run. Put
 * {@code loot.removeDrop} calls in {@code startup_scripts/} for immediate effect
 * on first launch, or run {@code /reload} in-game after the server starts.
 */
public class LootAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/loot");

    /**
     * Pre-registered removal rules: tableId → set of item IDs.
     * Populated by {@code loot.removeDrop(tableId, itemId)} at script load time.
     * Cleared on {@code /atomicoffe reload} via {@link #clearRules()}.
     */
    private static final Map<String, Set<String>> removalRules = new HashMap<>();

    // Cached reflection handles (set once in initReflectionHandles())
    private static Field lootTablePools;    // LootTable.pools
    private static Field lootTableFuncs;    // LootTable.functions
    private static Field lootTableType;     // LootTable.type
    private static Field lootTableRandSeq;  // LootTable.randomSequenceId
    private static Field lootPoolEntries;   // LootPool.entries
    private static Field itemEntryItem;     // ItemEntry.item

    // -----------------------------------------------------------------------
    // Fabric event registration
    // -----------------------------------------------------------------------

    /**
     * Registers both the REPLACE and MODIFY loot table listeners.
     * Must be called once from {@code Atomicoffe.onInitialize()}.
     */
    public static void registerFabricEvents() {
        initReflectionHandles();

        // REPLACE fires before MODIFY — rebuild the table without prohibited pools
        LootTableEvents.REPLACE.register((key, original, source, registries) -> {
            String tableId = key.getValue().toString();
            Set<String> toRemove = removalRules.get(tableId);
            if (toRemove == null || toRemove.isEmpty()) return null;
            return rebuildWithoutItems(original, toRemove, tableId);
        });

        // MODIFY fires after REPLACE — fire Lua event so scripts can add drops
        LootTableEvents.MODIFY.register((key, tableBuilder, source, registries) -> {
            String tableId = key.getValue().toString();
            List<ItemEntry.Builder> additions = new ArrayList<>();

            LuaTable ctx = new LuaTable();
            ctx.set("tableId", LuaString.valueOf(tableId));

            ctx.set("addDrop", new VarArgFunction() {
                @Override
                public Varargs invoke(Varargs args) {
                    String itemId = args.checkjstring(1);
                    int count = args.optint(2, 1);
                    Item item = Registries.ITEM.get(Identifier.of(itemId));
                    additions.add(ItemEntry.builder(item)
                            .apply(net.minecraft.loot.function.SetCountLootFunction
                                    .builder(ConstantLootNumberProvider.create(count))));
                    return LuaNil.NIL;
                }
            });

            LuaEventBus.INSTANCE.fire("loot.modify", ctx);

            for (ItemEntry.Builder entry : additions) {
                LootPool pool = LootPool.builder()
                        .rolls(ConstantLootNumberProvider.create(1))
                        .with(entry)
                        .build();
                ((FabricLootTableBuilder) tableBuilder).pool(pool);
            }
        });
    }

    /** Clears all pre-registered removal rules. Called on script reload. */
    public static void clearRules() {
        removalRules.clear();
    }

    // -----------------------------------------------------------------------
    // Lua global injection
    // -----------------------------------------------------------------------

    public static void inject(LuaRuntime runtime) {
        LuaTable loot = new LuaTable();

        // loot.removeDrop("tableId", "itemId") — pre-register at script load time
        loot.set("removeDrop", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue tableId, LuaValue itemId) {
                removalRules
                        .computeIfAbsent(tableId.checkjstring(), k -> new HashSet<>())
                        .add(itemId.checkjstring());
                return LuaNil.NIL;
            }
        });

        // loot.modifyTable("tableId", fn) — fires fn only for the given table
        loot.set("modifyTable", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue tableId, LuaValue fn) {
                String id = tableId.checkjstring();
                LuaFunction handler = (LuaFunction) fn.checkfunction();
                LuaEventBus.INSTANCE.register("loot.modify", new LuaFunction() {
                    @Override
                    public LuaValue call(LuaValue ctx) {
                        if (ctx instanceof LuaTable t
                                && id.equals(t.rawget("tableId").tojstring())) {
                            handler.call(ctx);
                        }
                        return LuaNil.NIL;
                    }
                });
                return LuaNil.NIL;
            }
        });

        runtime.setGlobal("loot", loot);
    }

    // -----------------------------------------------------------------------
    // REPLACE helper — rebuild table without prohibited pools
    // -----------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private static LootTable rebuildWithoutItems(LootTable original,
                                                  Set<String> toRemove,
                                                  String tableId) {
        if (lootTablePools == null) return null; // reflection init failed
        try {
            List<LootPool>     pools = (List<LootPool>)     lootTablePools.get(original);
            List<LootFunction> funcs = (List<LootFunction>) lootTableFuncs.get(original);
            ContextType        type  = (ContextType)        lootTableType.get(original);
            Optional<Identifier> seq = (Optional<Identifier>) lootTableRandSeq.get(original);

            LootTable.Builder builder = LootTable.builder().type(type);
            seq.ifPresent(builder::randomSequenceId);

            int removed = 0;
            for (LootPool pool : pools) {
                if (poolContainsOnlyProhibited(pool, toRemove)) {
                    removed++;
                } else {
                    ((FabricLootTableBuilder) builder).pool(pool);
                }
            }

            // Copy table-level loot functions (enchantment bonuses, etc.)
            ((FabricLootTableBuilder) builder).apply(funcs);

            if (removed > 0) {
                LOGGER.info("[loot] Removed {} pool(s) from '{}'", removed, tableId);
            }
            return builder.build();

        } catch (Exception e) {
            LOGGER.error("[loot] rebuildWithoutItems failed for '{}': {}", tableId, e.getMessage());
            return null; // keep original on failure
        }
    }

    @SuppressWarnings("unchecked")
    private static boolean poolContainsOnlyProhibited(LootPool pool, Set<String> toRemove) {
        if (lootPoolEntries == null || itemEntryItem == null) return false;
        try {
            List<LootPoolEntry> entries = (List<LootPoolEntry>) lootPoolEntries.get(pool);
            if (entries.isEmpty()) return false;
            for (LootPoolEntry entry : entries) {
                if (!(entry instanceof ItemEntry ie)) return false;
                RegistryEntry<Item> re = (RegistryEntry<Item>) itemEntryItem.get(ie);
                String id = Registries.ITEM.getId(re.value()).toString();
                if (!toRemove.contains(id)) return false; // at least one non-prohibited item
            }
            return true; // every entry in this pool is a prohibited item
        } catch (Exception e) {
            return false;
        }
    }

    // -----------------------------------------------------------------------
    // Reflection initialisation
    // -----------------------------------------------------------------------

    private static void initReflectionHandles() {
        try {
            lootTablePools   = rf(LootTable.class, "pools");
            lootTableFuncs   = rf(LootTable.class, "functions");
            lootTableType    = rf(LootTable.class, "type");
            lootTableRandSeq = rf(LootTable.class, "randomSequenceId");
            lootPoolEntries  = rf(LootPool.class,  "entries");
            itemEntryItem    = rf(ItemEntry.class,  "item");
            LOGGER.debug("[loot] Reflection handles initialised.");
        } catch (NoSuchFieldException e) {
            LOGGER.error("[loot] Reflection init failed — loot.removeDrop will be a no-op: {}", e.getMessage());
        }
    }

    private static Field rf(Class<?> clazz, String name) throws NoSuchFieldException {
        Field f = clazz.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
