package de.nexusrealms.atomicoffe.api;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.TwoArgFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lua global {@code MobEffectRegistry} (STARTUP phase) — register custom status effects.
 *
 * <pre>
 *   onEvent("mob_effect.registry", function(e)
 *     e.create("mymod:haste_ii", {
 *       category = "beneficial",  -- "beneficial" | "harmful" | "neutral"  (default "neutral")
 *       color    = 0xFFAA00,      -- RGB particle colour (default 0xFFFFFF)
 *     })
 *   end)
 * </pre>
 *
 * <p>Scripts can then reference the effect by its identifier when using
 * commands or world interaction helpers.  Cannot be hot-reloaded.
 */
public class MobEffectRegistryAPI {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/mob-effects");

    private MobEffectRegistryAPI() {}

    public static LuaTable buildLuaTable() {
        LuaTable t = new LuaTable();

        t.set("create", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue idVal, LuaValue settingsVal) {
                String idStr = idVal.isstring() ? idVal.tojstring() : null;
                if (idStr == null) {
                    LOGGER.warn("[Lua] mob_effect.create: first arg must be a string identifier");
                    return LuaValue.NIL;
                }
                Identifier id = Identifier.tryParse(idStr);
                if (id == null) {
                    LOGGER.warn("[Lua] mob_effect.create: invalid identifier '{}'", idStr);
                    return LuaValue.NIL;
                }

                StatusEffectCategory category = StatusEffectCategory.NEUTRAL;
                int color = 0xFFFFFF;

                if (settingsVal.istable()) {
                    LuaTable st = (LuaTable) settingsVal;

                    LuaValue catVal = st.get("category");
                    if (!catVal.isnil()) {
                        category = switch (catVal.tojstring().toLowerCase()) {
                            case "beneficial" -> StatusEffectCategory.BENEFICIAL;
                            case "harmful"    -> StatusEffectCategory.HARMFUL;
                            default           -> StatusEffectCategory.NEUTRAL;
                        };
                    }

                    LuaValue colorVal = st.get("color");
                    if (!colorVal.isnil()) color = colorVal.toint();
                }

                final StatusEffectCategory finalCategory = category;
                final int finalColor = color;

                try {
                    RegistryKey<StatusEffect> key = RegistryKey.of(Registries.STATUS_EFFECT.getKey(), id);
                    StatusEffect effect = new StatusEffect(finalCategory, finalColor) {};
                    RegistryEntry<StatusEffect> entry = Registry.registerReference(
                            Registries.STATUS_EFFECT, key, effect);
                    LOGGER.info("[Lua] Registered mob effect: {} (category={}, color=#{})",
                            id, finalCategory, String.format("%06X", finalColor));
                } catch (Exception e) {
                    LOGGER.error("[Lua] Failed to register mob effect '{}': {}", idStr, e.getMessage(), e);
                }
                return LuaValue.NIL;
            }
        });

        return t;
    }
}
