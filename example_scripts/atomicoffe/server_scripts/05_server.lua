-- server_scripts/05_server.lua
-- Demonstrates: server, player context (health/xp/gamemode), events

-- Broadcast a greeting when the server starts
onEvent("server.started", function()
    schedule.after(100, function()
        server.broadcast("[atomicoffe] Server is live! TPS: " .. string.format("%.1f", server.getTps()))
    end)
end)

-- Heal + full-feed when a player joins (welcome gift)
onEvent("player.logged_in", function(ctx)
    local p = ctx.player
    schedule.after(20, function()
        p.setHealth(p.getMaxHealth())
        p.setFoodLevel(20)
        p.setSaturation(5.0)
        p.sendTitle("Welcome back!", p.name, 10, 60, 20)
        p.tell("[atomicoffe] You have " .. p.getXpLevel() .. " XP levels.")
    end)
end)

-- player.chat — echo modified message to console
onEvent("player.chat", function(ctx)
    print("[chat] " .. ctx.player.name .. ": " .. ctx.message)
end)

-- player.death — log death cause
onEvent("player.death", function(ctx)
    local p = ctx.player
    print("[death] " .. p.name .. " died from: " .. ctx.source)
    -- Give 3 second warning if health drops below 5
    if ctx.damage > p.getHealth() - 1 then
        server.broadcast(p.name .. " just died from " .. ctx.source .. "!")
    end
end)

-- player.respawn — restore some food on respawn
onEvent("player.respawn", function(ctx)
    local p = ctx.player
    p.setFoodLevel(10)
    p.tell("You respawned. Stay safe!")
end)

-- entity.killed — announce player kills
onEvent("entity.killed", function(ctx)
    if ctx.player then
        local killer = ctx.player.name
        local killed  = ctx.killed.get and ctx.killed or nil
        server.broadcast(killer .. " slew something!")
    end
end)

-- item.used — detect golden apple use
onEvent("item.used", function(ctx)
    if ctx.item == "minecraft:golden_apple" then
        ctx.player.tell("Tasty! Golden apple activated.")
    end
end)
