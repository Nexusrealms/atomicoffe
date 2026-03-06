-- client_scripts/hud.lua
-- Client-side scripting: HUD rendering, keybinds, and client events.

-- Show a simple debug message when the player presses R
client.registerKeybind("atomicoffe.test", "KEY_R", function()
    client.sendMessage("§eLua keybind fired! Player: " .. (client.getPlayer() and client.getPlayer().name or "?"))
end)

-- Draw a custom HUD element every frame
-- (Un-comment and adjust to taste)
--
-- client.onHudRender(function(e)
--     -- e.tickDelta is a float representing sub-tick progress
--     -- Use the DrawContext via Fabric's HudRenderCallback API
--     -- (direct DrawContext access is not yet exposed in this API version)
-- end)
