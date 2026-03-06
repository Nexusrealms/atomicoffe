package de.nexusrealms.atomicoffe.api;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.TwoArgFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lets Lua scripts register new blocks during the STARTUP phase.
 *
 * <pre>
 *   onEvent("block.registry", function(e)
 *     e.create("mymod:ruby_block", {
 *       hardness   = 3.0,
 *       resistance = 3.0,
 *       sounds     = "stone",   -- "stone", "wood", "grass", "gravel", "sand", "metal", "glass"
 *       mapColor   = "red"
 *     })
 *   end)
 * </pre>
 *
 * <p>A corresponding {@link BlockItem} is automatically registered so the
 * block can be held and placed by players.
 *
 * <p><b>Note:</b> block registration cannot be hot-reloaded; a full restart is required.
 */
public class BlockRegistryAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/blocks");

    private BlockRegistryAPI() {}

    /**
     * Build the Lua table passed as context to the {@code "block.registry"} event.
     */
    public static LuaTable buildLuaTable() {
        LuaTable t = new LuaTable();

        t.set("create", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue idVal, LuaValue settingsVal) {
                String idStr = idVal.isstring() ? idVal.tojstring() : null;
                if (idStr == null) {
                    LOGGER.warn("[Lua] block.create: first argument must be a string identifier");
                    return LuaValue.NIL;
                }

                Identifier id = Identifier.tryParse(idStr);
                if (id == null) {
                    LOGGER.warn("[Lua] block.create: invalid identifier '{}'", idStr);
                    return LuaValue.NIL;
                }

                AbstractBlock.Settings settings = AbstractBlock.Settings.create();

                if (settingsVal.istable()) {
                    LuaTable st = (LuaTable) settingsVal;

                    LuaValue hardness = st.get("hardness");
                    LuaValue resistance = st.get("resistance");
                    if (!hardness.isnil() && !resistance.isnil()) {
                        settings.strength((float) hardness.todouble(), (float) resistance.todouble());
                    } else if (!hardness.isnil()) {
                        settings.strength((float) hardness.todouble());
                    }

                    LuaValue sounds = st.get("sounds");
                    if (!sounds.isnil()) {
                        settings.sounds(parseSoundGroup(sounds.tojstring()));
                    }

                    LuaValue luminance = st.get("luminance");
                    if (!luminance.isnil()) {
                        int lv = luminance.toint();
                        settings.luminance(state -> lv);
                    }

                    LuaValue noCollision = st.get("noCollision");
                    if (!noCollision.isnil() && noCollision.toboolean()) {
                        settings.noCollision();
                    }

                    LuaValue transparent = st.get("transparent");
                    if (!transparent.isnil() && transparent.toboolean()) {
                        settings.nonOpaque();
                    }
                }

                try {
                    RegistryKey<Block> blockKey = RegistryKey.of(Registries.BLOCK.getKey(), id);
                    settings.registryKey(blockKey);
                    Block block = new Block(settings);
                    Registry.register(Registries.BLOCK, id, block);

                    // Register the corresponding BlockItem
                    RegistryKey<Item> itemKey = RegistryKey.of(Registries.ITEM.getKey(), id);
                    Item.Settings itemSettings = new Item.Settings().registryKey(itemKey);
                    Registry.register(Registries.ITEM, id, new BlockItem(block, itemSettings));

                    LOGGER.info("[Lua] Registered block: {}", id);
                } catch (Exception e) {
                    LOGGER.error("[Lua] Failed to register block '{}': {}", idStr, e.getMessage(), e);
                }
                return LuaValue.NIL;
            }
        });

        return t;
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private static BlockSoundGroup parseSoundGroup(String name) {
        return switch (name.toLowerCase()) {
            case "wood"   -> BlockSoundGroup.WOOD;
            case "grass"  -> BlockSoundGroup.GRASS;
            case "gravel" -> BlockSoundGroup.GRAVEL;
            case "sand"   -> BlockSoundGroup.SAND;
            case "metal"  -> BlockSoundGroup.METAL;
            case "glass"  -> BlockSoundGroup.GLASS;
            case "cloth", "wool" -> BlockSoundGroup.WOOL;
            default       -> BlockSoundGroup.STONE;
        };
    }
}
