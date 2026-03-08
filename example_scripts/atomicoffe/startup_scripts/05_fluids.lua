-- startup_scripts/05_fluids.lua
-- Custom fluid registration (runs once at startup — requires restart to change)
--
-- FluidRegistry.create(id, settings) registers a still/flowing fluid pair,
-- a placed fluid block, and a bucket item — all under the given namespace.
--
-- BUCKET TEXTURE: Add a 16x16 PNG to
--   <gameDir>/atomicoffe/assets/atomicoffe/textures/fluid/acid.png

-- Register a custom fluid called "acid".
-- This creates:
--   atomicoffe:acid           → still fluid
--   atomicoffe:flowing_acid   → flowing fluid (auto-named)
--   atomicoffe:acid_fluid     → placed fluid block
--   atomicoffe:acid_bucket    → bucket item
FluidRegistry.create("atomicoffe:acid", {
    flowing = "atomicoffe:flowing_acid",  -- optional; defaults to "flowing_<name>"
})

print("[atomicoffe] Custom fluids registered.")
