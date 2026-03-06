-- server_scripts/events.lua
-- Handles player and world events.

-- Greet players when they join
onEvent("player.logged_in", function(e)
    -- e.player.name  : the player's name (string)
    -- e.player.pos   : {x, y, z} table
    -- e.player.tell  : function(msg) – send a chat message to this player
    -- e.player.kick  : function(reason) – kick the player

    e.player.tell("§aWelcome to the server, §e" .. e.player.name .. "§a!")
    logger.info("Player joined: " .. e.player.name)
end)

-- Announce when a player leaves
onEvent("player.logged_out", function(e)
    logger.info("Player left: " .. e.player.name)
end)

-- React to block breaking
onEvent("player.break_block", function(e)
    -- e.block.id  : "minecraft:stone" etc.
    -- e.block.pos : {x, y, z}
    -- e.player    : same as above

    if e.block.id == "minecraft:diamond_ore" then
        e.player.tell("§bYou found diamonds at "
            .. e.block.pos.x .. ", "
            .. e.block.pos.y .. ", "
            .. e.block.pos.z)
    end
end)

-- Log entity spawns
onEvent("entity.spawned", function(e)
    -- e.entity.type  : "minecraft:zombie" etc.
    -- e.entity.uuid  : UUID string
    -- e.entity.pos   : {x, y, z}
    -- e.entity.kill  : function()
    -- e.entity.discard : function()

    if e.entity.type == "minecraft:phantom" then
        logger.info("A Phantom spawned at "
            .. e.entity.pos.x .. ", "
            .. e.entity.pos.y .. ", "
            .. e.entity.pos.z)
        -- Uncomment to remove all phantoms automatically:
        -- e.entity.discard()
    end
end)
