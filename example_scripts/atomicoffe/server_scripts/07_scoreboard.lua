-- server_scripts/07_scoreboard.lua
-- Demonstrates: scoreboard, player.data, player context XP/gamemode

-- Create a "kills" objective if it doesn't exist yet
scoreboard.createObjective("kills", "Player Kills")

-- Track entity kills per player
onEvent("entity.killed", function(ctx)
    if ctx.player then
        local name = ctx.player.name
        local uuid = ctx.player.uuid
        local kills = scoreboard.add(name, "kills", 1)
        data.set(uuid, "kills", kills)

        -- Reward milestones
        if kills == 10 then
            ctx.player.tell("10 kills! Here's a bonus sword.")
            ctx.player.give("minecraft:iron_sword", 1)
            ctx.player.addXp(50)
        elseif kills == 50 then
            ctx.player.tell("50 kills! Legendary status!")
            ctx.player.give("minecraft:diamond_sword", 1)
            ctx.player.setXpLevel(10)
            server.broadcast(ctx.player.name .. " reached 50 kills!")
        end
    end
end)

-- Print kill count when a player joins
onEvent("player.logged_in", function(ctx)
    local p = ctx.player
    local kills = data.get(p.uuid, "kills") or 0
    p.tell("Your kill count: " .. kills)
end)
