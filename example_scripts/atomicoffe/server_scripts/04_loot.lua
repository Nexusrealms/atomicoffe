-- server_scripts/04_loot.lua
-- Modify loot tables.
--
-- NOTE: loot tables load at world open, before server_scripts/ run.
-- • loot.removeDrop rules registered HERE work after the NEXT /reload.
-- • For removals to apply on first launch, put them in startup_scripts/.
-- • addDrop via onEvent fires on every loot reload including /reload.

-- Remove cobblestone from stone block drops
loot.removeDrop("minecraft:blocks/stone", "minecraft:cobblestone")

-- Remove gravel from... gravel drops (for silk-touch-only gravel)
-- loot.removeDrop("minecraft:blocks/gravel", "minecraft:gravel")

-- Add a bonus emerald to coal ore drops
loot.modifyTable("minecraft:blocks/coal_ore", function(e)
    e.addDrop("minecraft:emerald", 1)
end)

-- Add a nether star to the simple dungeon chest loot pool
loot.modifyTable("minecraft:chests/simple_dungeon", function(e)
    e.addDrop("minecraft:nether_star", 1)
end)

-- General handler: add a ruby to any diamond-related drop
onEvent("loot.modify", function(e)
    if e.tableId == "minecraft:blocks/diamond_ore" or
       e.tableId == "minecraft:blocks/deepslate_diamond_ore" then
        e.addDrop("atomicoffe:ruby", 1)
    end
end)

print("[atomicoffe] Loot modification rules registered. Run /reload to apply removals.")
