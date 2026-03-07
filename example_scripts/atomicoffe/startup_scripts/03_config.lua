-- startup_scripts/03_config.lua
-- Initialise default config values if they don't exist yet.
-- config.json lives at:  run/atomicoffe/config.json

if not config.has("motd") then
    config.set("motd", "Welcome to the server!")
end

if not config.has("joinSound") then
    config.set("joinSound", true)
end

if not config.has("maxHomesPerPlayer") then
    config.set("maxHomesPerPlayer", 3)
end

print("[atomicoffe] Config initialised. Values:")
print("  motd               = " .. tostring(config.get("motd")))
print("  joinSound          = " .. tostring(config.get("joinSound")))
print("  maxHomesPerPlayer  = " .. tostring(config.get("maxHomesPerPlayer")))
