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

-- Log server start with current world time
onEvent("server.started", function()
    print("[atomicoffe] Server started! World time: " .. tostring(world.getTime()))
    print("[atomicoffe] Dimension: " .. tostring(world.getDimension()))
end)

onEvent("server.stopping", function()
    print("[atomicoffe] Server stopping.")
end)
