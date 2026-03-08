-- startup_scripts/06_mob_effects.lua
-- Custom status-effect registration (runs once at startup)
--
-- MobEffectRegistry.create(id, settings) registers a new StatusEffect.
-- category: "beneficial" | "harmful" | "neutral"  (default "neutral")
-- color:    RGB integer for the particle colour

MobEffectRegistry.create("atomicoffe:caffeine_rush", {
    category = "beneficial",
    color    = 0xFFAA00,
})

MobEffectRegistry.create("atomicoffe:over_roasted", {
    category = "harmful",
    color    = 0x7700CC,
})

print("[atomicoffe] Custom mob effects registered.")
