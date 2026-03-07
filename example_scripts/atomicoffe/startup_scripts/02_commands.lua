-- startup_scripts/02_commands.lua
-- Registers custom server commands.  All ctx.player fields are
-- available directly: ctx.player.name, ctx.player.tell(), ctx.player.setHealth(), etc.

-- /heal  — heal the executing player to full health
command.register("heal", function(ctx)
    if ctx.player then
        ctx.player.setHealth(ctx.player.getMaxHealth())
        ctx.player.tell("\xC2\xA7aHealed to " .. ctx.player.getMaxHealth() .. " HP!")
    else
        ctx.reply("This command must be run by a player.")
    end
end)

-- /feed  — fill food and saturation
command.register("feed", function(ctx)
    if ctx.player then
        ctx.player.setFoodLevel(20)
        ctx.player.setSaturation(5.0)
        ctx.player.tell("\xC2\xA7aYou have been fed!")
    else
        ctx.reply("This command must be run by a player.")
    end
end)

-- /stats — show health, food, XP level
command.register("stats", function(ctx)
    if ctx.player then
        local p = ctx.player
        p.tell(string.format(
            "\xC2\xA7eHP: \xC2\xA7c%.1f/%.1f  \xC2\xA7eFood: \xC2\xA7a%d  \xC2\xA7eXP: \xC2\xA7b%d",
            p.getHealth(), p.getMaxHealth(), p.getFoodLevel(), p.getXpLevel()
        ))
    else
        ctx.reply("Must be run by a player.")
    end
end)

-- /whoami — print your own name
command.register("whoami", function(ctx)
    if ctx.player then
        ctx.player.tell("You are: " .. ctx.player.name)
    else
        ctx.reply("You are the server console.")
    end
end)

-- /motd — read a message from config
command.register("motd", function(ctx)
    local msg = config.get("motd") or "No MOTD set."
    ctx.reply(msg)
end)

print("[atomicoffe] Custom commands registered: /heal /feed /stats /whoami /motd")
