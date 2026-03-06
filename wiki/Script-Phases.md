# Script Phases

Atomicoffe loads scripts in three distinct **phases**, each with its own purpose
and available globals.

## STARTUP
**Directory:** `atomicoffe/startup_scripts/`  
**Runs:** Once at mod initialization (before the world loads)  
**Purpose:** Register custom items, blocks, commands, and pre-queue recipes.

**Available globals:** `print`, `log`, `onEvent`, `config`, `resources`,
`ItemRegistry`, `BlockRegistry`, `Recipes`, `command`

```lua
-- startup_scripts/01_items.lua
ItemRegistry.create("atomicoffe:ruby", {
    maxCount = 64,
    rarity = "uncommon"
})
```

## SERVER
**Directory:** `atomicoffe/server_scripts/`  
**Runs:** Every time a server/world starts (also re-run on `/atomicoffe reload server`)  
**Purpose:** Game logic, world events, recipes, loot tables, commands, scheduling.

**Available globals:** All STARTUP globals plus `world`, `server`, `scoreboard`,
`data`, `schedule`, `loot`, `Recipes`

```lua
-- server_scripts/greet.lua
onEvent("player.logged_in", function(ctx)
    ctx.player.tell("Welcome to the server!")
end)
```

## CLIENT
**Directory:** `atomicoffe/client_scripts/`  
**Runs:** On the client side after connecting  
**Purpose:** HUD rendering, keybinds, client-side messages, client scheduling.

**Available globals:** `print`, `log`, `onEvent`, `config`, `resources`,
`data`, `schedule`, `client`

```lua
-- client_scripts/hud.lua
client.onHudRender(function()
    -- custom HUD drawing
end)
```

## Script Execution Order
Within each phase, files are executed in **alphabetical order** by filename.
Prefix with numbers to control order: `01_init.lua`, `02_events.lua`, etc.
