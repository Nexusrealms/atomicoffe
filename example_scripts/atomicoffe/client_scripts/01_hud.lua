-- client_scripts/01_hud.lua
-- Client-side HUD rendering and keybinds.
-- Key names: single letters ("G"), or GLFW names ("GLFW_KEY_G") both work.

-- ----- HUD (fires every frame, draw API coming soon) -----
client.onHudRender(function(e)
    -- e.tickDelta is available for smooth animations
    -- Future: draw.text("Hello", 4, 4, 0xFFFFFF)
end)

-- G — send a greeting
client.registerKeybind("atomicoffe.hello", "G", function()
    client.sendMessage("Hello from Lua!")
end)

-- H — show current position
client.registerKeybind("atomicoffe.pos", "H", function()
    local p = client.getPlayer()
    if p then
        client.sendMessage(string.format("Pos: %.1f, %.1f, %.1f", p.x, p.y, p.z))
    end
end)

-- J — show the configured MOTD
client.registerKeybind("atomicoffe.motd", "J", function()
    local motd = config.get("motd") or "(no motd configured)"
    client.sendMessage("MOTD: " .. motd)
end)

-- K — show what you're holding
client.registerKeybind("atomicoffe.helditem", "K", function()
    local p = client.getPlayer()
    if p then
        local item = p.mainHandItem
        if item == "minecraft:air" then
            client.sendMessage("Holding: (nothing)")
        else
            client.sendMessage("Holding: " .. item)
        end
    end
end)

print("[atomicoffe] Client keybinds registered: G=hello  H=pos  J=motd  K=item")
