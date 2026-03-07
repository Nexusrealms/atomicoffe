-- startup_scripts/01_items.lua
-- Registers custom items and blocks at mod-init time (before the server starts).
--
-- TEXTURES: Drop your 16×16 PNGs (or any size) into:
--   <gameDir>/atomicoffe/assets/atomicoffe/textures/item/<name>.png
--   <gameDir>/atomicoffe/assets/atomicoffe/textures/block/<name>.png
--
-- Default model JSON files are auto-generated next to the textures
-- on first launch. Press F3+T in-game to reload them without restarting.

-- Simple gem item (stack 64)
-- Texture: assets/atomicoffe/textures/item/ruby.png  (green/emerald placeholder)
ItemRegistry.create("atomicoffe:ruby", {
    maxCount = 64
})

-- Tool-like item with durability
-- Texture: assets/atomicoffe/textures/item/lua_wand.png  (blaze rod placeholder)
ItemRegistry.create("atomicoffe:lua_wand", {
    maxCount  = 1,
    maxDamage = 250
})

-- Fire-proof gem variant
-- Texture: assets/atomicoffe/textures/item/nether_ruby.png  (amethyst shard placeholder)
ItemRegistry.create("atomicoffe:nether_ruby", {
    maxCount = 64,
    fireproof = true
})

-- Block of compacted ruby (metal sounds, hard)
-- Texture: assets/atomicoffe/textures/block/ruby_block.png  (emerald block placeholder)
BlockRegistry.create("atomicoffe:ruby_block", {
    hardness   = 5.0,
    resistance = 6.0,
    sounds     = "metal",
    luminance  = 0
})

-- Glowing lamp block (transparent, glass sounds, emits light lvl 15)
-- Texture: assets/atomicoffe/textures/block/glowstone_lamp.png  (shroomlight placeholder)
BlockRegistry.create("atomicoffe:glowstone_lamp", {
    hardness    = 0.3,
    sounds      = "glass",
    luminance   = 15,
    transparent = true
})

print("[atomicoffe] Custom items and blocks registered.")
