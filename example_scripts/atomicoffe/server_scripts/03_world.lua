-- server_scripts/03_world.lua
-- Demonstrates the world API. All calls require an active server — safe
-- to use inside onEvent("server.started", ...) or other server events.

onEvent("server.started", function()
    -- Print time info
    local time = world.getTimeOfDay()
    if time < 6000 then
        print("[world] It is morning (" .. time .. ")")
    elseif time < 12000 then
        print("[world] It is afternoon (" .. time .. ")")
    else
        print("[world] It is night (" .. time .. ")")
    end
end)

-- /checkblock <hardcoded to 0,64,0 for demo>
command.register("checkblock", function(ctx)
    local id = world.getBlock(0, 64, 0)
    ctx.reply("Block at (0,64,0): " .. tostring(id))
end)

-- /day and /night — actually set the time
command.register("day", function(ctx)
    world.setTimeOfDay(1000)
    ctx.reply("Time set to day.")
end)

command.register("night", function(ctx)
    world.setTimeOfDay(13000)
    ctx.reply("Time set to night.")
end)

-- /spawnfireball — spawn a fireball at (0, 80, 0)
command.register("spawnfireball", function(ctx)
    world.spawnEntity("minecraft:fireball", 0, 80, 0)
    world.spawnParticle("minecraft:flame", 0, 80, 0, 30)
    ctx.reply("Spawned a fireball at (0, 80, 0)!")
end)
