# Getting Started

## Requirements
- Minecraft 1.21.11
- Fabric Loader 0.18.4+
- Fabric API 0.141.3+1.21.11+

## Installation
1. Drop `atomicoffe-1.0-SNAPSHOT.jar` into your `mods/` folder alongside Fabric API.
2. Launch the game once — Atomicoffe will create the following directory tree:
   ```
   <gameDir>/
   └── atomicoffe/
       ├── startup_scripts/   ← runs once at mod init
       ├── server_scripts/    ← runs each time a world/server starts
       ├── client_scripts/    ← runs on the client side
       ├── config.json        ← persistent key/value config
       └── playerdata/        ← per-player JSON storage
   ```
3. Create a `.lua` file in the appropriate folder (e.g. `server_scripts/hello.lua`).
4. Join your world and run `/atomicoffe reload` to hot-reload without restarting.

## Your First Script

**`server_scripts/hello.lua`**
```lua
-- Greet every player who joins
onEvent("player.logged_in", function(ctx)
    local p = ctx.player
    p.tell("§aWelcome, " .. p.name .. "! You have " .. p.getXpLevel() .. " XP levels.")
    server.broadcast("§e" .. p.name .. " joined the server!")
end)
```

## Hot Reload
```
/atomicoffe reload          -- reload all phases
/atomicoffe reload server   -- reload server scripts only
/atomicoffe reload startup  -- reload startup scripts (items, blocks, commands)
/atomicoffe reload client   -- reload client scripts
```
