-- startup_scripts/08_vampire_setup.lua
-- Register vampire-specific status effects and items

-- Bloodlust: speed + strength boost when well-fed
MobEffectRegistry.create("atomicoffe:bloodlust", {
    category = "beneficial",
    color    = 0xFF2200,
})

-- Blood Drain: the hunger-like weakness from being blood-starved
MobEffectRegistry.create("atomicoffe:blood_drain", {
    category = "harmful",
    color    = 0x330011,
})

print("[Vampire] Startup: effects registered.")
