-- loot_demo.lua  (server_scripts/)
-- Demonstrates the loot table modification API.
--
-- NOTE: loot tables are loaded BEFORE server scripts run on first startup.
-- Put loot.removeDrop / loot.modifyTable calls in startup_scripts/ for the
-- initial load, OR run /reload in-game after the server starts.
--
-- Adding drops: register an onEvent handler — it fires on every loot reload.
-- Removing drops: call loot.removeDrop(tableId, itemId) at script load time.

-- Remove cobblestone from stone drops (takes effect on next /reload or server restart)
loot.removeDrop("minecraft:blocks/stone", "minecraft:cobblestone")

-- Add a diamond to every stone block break
onEvent("loot.modify", function(e)
    if e.tableId == "minecraft:blocks/stone" then
        e.addDrop("minecraft:diamond", 1)
        print("[loot] Added diamond to stone drops")
    end

    -- Add a gold ingot to creeper drops
    if e.tableId == "minecraft:entities/creeper" then
        e.addDrop("minecraft:gold_ingot", 2)
    end
end)

-- Convenience wrapper — only fires for the given table
loot.modifyTable("minecraft:blocks/coal_ore", function(e)
    e.addDrop("minecraft:diamond", 1)
    print("[loot] Added bonus diamond to coal ore drops")
end)

loot.modifyTable("minecraft:chests/simple_dungeon", function(e)
    e.addDrop("minecraft:nether_star", 1)
    print("[loot] Added nether star to dungeon chest loot")
end)
