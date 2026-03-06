-- config_demo.lua  (startup_scripts/)
-- Demonstrates the persistent config API.

-- Save a value (written to atomicoffe/config.json immediately)
config.set("welcomeMessage", "Hello from Lua!")
config.set("maxPlayers", 20)
config.set("debugMode", false)

-- Read values back
local msg = config.get("welcomeMessage")
print("Config loaded. welcomeMessage = " .. tostring(msg))

-- Conditional logic using stored state
if config.get("debugMode") then
    print("[debug] Debug mode is ON")
end

-- Register commands based on config
command.register("hello", function(ctx)
    local welcome = config.get("welcomeMessage") or "Hello!"
    if ctx.player then
        ctx.player.tell(welcome)
    else
        ctx.reply(welcome)
    end
end)

-- resources: print the path where you can put custom textures/models
print("Asset directory: " .. resources.assetsPath())

-- Check if a custom sound file exists
if resources.exists("my_namespace/sounds/custom.ogg") then
    print("Custom sound found!")
end
