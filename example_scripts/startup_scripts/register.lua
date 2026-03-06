-- startup_scripts/register.lua
-- Runs ONCE during mod initialization.
-- ⚠ Item & block registration CANNOT be hot-reloaded.
--   A full game restart is required if you change this file.

-- Register a custom item
onEvent("item.registry", function(e)
    e.create("atomicoffe:ruby", {
        maxCount = 64
    })
    print("Registered atomicoffe:ruby")
end)

-- Register a custom block
onEvent("block.registry", function(e)
    e.create("atomicoffe:ruby_block", {
        hardness   = 3.0,
        resistance = 3.0,
        sounds     = "stone"
    })
    print("Registered atomicoffe:ruby_block")
end)
