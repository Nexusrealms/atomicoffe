-- world_demo.lua  (server_scripts/)
-- Demonstrates the world interaction API.

onEvent("server.started", function()
    print("World API demo loaded. Server time: " .. tostring(world.getTime()))
    print("Dimension: " .. tostring(world.getDimension()))
    print("Time of day: " .. tostring(world.getTimeOfDay()))
    print("Is raining: " .. tostring(world.isRaining()))
end)

onEvent("player.logged_in", function(e)
    local name = e.player.name
    print(name .. " joined. Server time = " .. tostring(world.getTime()))

    -- Spawn a firework burst above spawn
    world.spawnParticle("minecraft:firework", 0, 100, 0, 20)
end)

-- Example: set a block via command
command.register("setstone", function(ctx)
    if ctx.player then
        world.setBlock(0, 64, 0, "minecraft:stone")
        ctx.player.tell("Placed stone at 0,64,0")
    end
end)

-- Example: get the block at a position
command.register("checkblock", function(ctx)
    local blockId = world.getBlock(0, 64, 0)
    if ctx.player then
        ctx.player.tell("Block at 0,64,0 is: " .. tostring(blockId))
    end
end)

-- Example: set peaceful time (midnight)
command.register("midnight", function(ctx)
    world.setTimeOfDay(18000)
    ctx.reply("Set time to midnight.")
end)

-- Example: spawn a creeper at origin
command.register("spawnboss", function(ctx)
    world.spawnEntity("minecraft:creeper", 0, 65, 0)
    ctx.reply("Spawned a creeper at origin!")
end)
