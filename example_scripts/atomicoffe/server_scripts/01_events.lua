-- server_scripts/01_events.lua
-- Reacts to player and world events.

-- Greet players on join using the configured MOTD
onEvent("player.logged_in", function(e)
    local motd = config.get("motd") or "Welcome!"
    e.player.tell("[Server] " .. motd)
    print("[atomicoffe] " .. e.player.name .. " joined the game.")
end)

onEvent("player.logged_out", function(e)
    print("[atomicoffe] " .. e.player.name .. " left the game.")
end)

-- Announce block breaks in chat (example: only diamond ore)
onEvent("player.break_block", function(e)
    if e.block.id == "minecraft:diamond_ore" or
       e.block.id == "minecraft:deepslate_diamond_ore" then
        e.player.tell("Nice find! You broke " .. e.block.id)
        print("[atomicoffe] " .. e.player.name .. " broke diamond ore at "
              .. e.block.pos.x .. "," .. e.block.pos.y .. "," .. e.block.pos.z)
    end
end)

-- Fire when a player places a block
onEvent("block.placed", function(e)
    -- e.block.id, e.block.pos, e.player
    if e.block.id == "minecraft:tnt" then
        e.player.tell("Careful with that TNT!")
    end
end)

-- Fire when a player right-clicks a block
onEvent("block.right_clicked", function(e)
    -- e.block.id, e.block.pos, e.player, e.hand
    -- Return false to cancel the interaction (not yet cancellable via this hook)
end)

-- Cancel farmland trampling for all players (protect farms)
onEvent("block.farmland_trampled", function(e)
    -- Return false to prevent the farmland from turning to dirt
    if e.player then
        e.player.tell("Don't trample the crops!")
        return false  -- cancel
    end
end)

-- Announce when items are crafted
onEvent("item.crafted", function(e)
    -- e.player, e.item, e.count
    print("[atomicoffe] " .. e.player.name .. " crafted " .. e.count .. "x " .. e.item)
end)

-- Announce when items are smelted
onEvent("item.smelted", function(e)
    -- e.item, e.count  (no player context — furnaces are block entities)
    print("[atomicoffe] Furnace produced " .. e.count .. "x " .. e.item)
end)

-- Cancel entity damage (example: make players immune to fire)
onEvent("entity.hurt", function(e)
    -- e.entity, e.damage, e.source
    -- Return false to cancel the damage
    if e.source == "in_fire" or e.source == "on_fire" then
        return false  -- invincible to fire
    end
end)

-- Cancel entity death (example: keep mobs alive below a health threshold)
onEvent("entity.death", function(e)
    -- e.entity, e.damage, e.source
    -- Return false to cancel the death
end)

-- Log server start with current world time
onEvent("server.started", function()
    print("[atomicoffe] Server started! World time: " .. tostring(world.getTime()))
    print("[atomicoffe] Dimension: " .. tostring(world.getDimension()))
    -- List all loaded dimensions
    local dims = world.getDimensions()
    for i, dim in ipairs(dims) do
        print("[atomicoffe]   Loaded dimension: " .. dim)
    end
end)

onEvent("server.stopping", function()
    print("[atomicoffe] Server stopping.")
end)

-- Fires for each loaded dimension when the world loads/unloads
onEvent("level.loaded", function(e)
    print("[atomicoffe] Level loaded: " .. e.dimension)
end)

onEvent("level.unloaded", function(e)
    print("[atomicoffe] Level unloaded: " .. e.dimension)
end)

-- Access another dimension's blocks
onEvent("server.started", function()
    -- Get blocks in the Nether
    local nether = world.inDimension("minecraft:the_nether")
    -- nether.getBlock(0, 64, 0)  -- would return the nether block at that position
end)
