# Examples

## Heal & feed on join

```lua
-- server_scripts/welcome.lua
onEvent("player.logged_in", function(ctx)
    local p = ctx.player
    schedule.after(20, function()
        p.setHealth(p.getMaxHealth())
        p.setFoodLevel(20)
        p.setSaturation(5.0)
        p.sendTitle("Welcome!", p.name, 10, 60, 20)
    end)
end)
```

---

## Kill-counter with scoreboard rewards

```lua
-- server_scripts/kills.lua
scoreboard.createObjective("kills", "Player Kills")

onEvent("entity.killed", function(ctx)
    if not ctx.player then return end
    local kills = scoreboard.add(ctx.player.name, "kills", 1)
    data.set(ctx.player.uuid, "kills", kills)

    if kills == 10 then
        ctx.player.give("minecraft:iron_sword", 1)
        ctx.player.tell("10 kills! You earned an iron sword.")
    elseif kills == 50 then
        ctx.player.give("minecraft:diamond_sword", 1)
        server.broadcast(ctx.player.name .. " reached 50 kills!")
    end
end)
```

---

## Timed announcements

```lua
-- server_scripts/announce.lua
schedule.every(6000, function()   -- every 5 minutes
    server.broadcast("[Auto] Players online: " .. server.getPlayerCount()
        .. " | TPS: " .. string.format("%.1f", server.getTps()))
end)
```

---

## Death message broadcast

```lua
-- server_scripts/deaths.lua
onEvent("player.death", function(ctx)
    server.broadcast("§c" .. ctx.player.name .. " died from: " .. ctx.source)
end)
```

---

## Custom `/heal` command

```lua
-- startup_scripts/commands.lua
command.register("heal", function(ctx)
    local p = ctx.player
    p.setHealth(p.getMaxHealth())
    p.setFoodLevel(20)
    p.tell("§aYou have been healed!")
end)
```

---

## Detect golden apple use

```lua
-- server_scripts/items.lua
onEvent("item.used", function(ctx)
    if ctx.item == "minecraft:golden_apple" then
        ctx.player.tell("§6Tasty! Golden apple activated.")
        schedule.after(400, function()
            ctx.player.tell("§6Golden apple effects wearing off…")
        end)
    end
end)
```

---

## Per-player persistent data

```lua
-- server_scripts/playtime.lua
onEvent("player.logged_in", function(ctx)
    local visits = (data.get(ctx.player.uuid, "visits") or 0) + 1
    data.set(ctx.player.uuid, "visits", visits)
    ctx.player.tell("Visit #" .. visits .. " — welcome back!")
end)
```

---

## Set weather via command

```lua
-- startup_scripts/commands.lua
command.register("sunny", function()
    server.setWeather("clear")
    server.broadcast("§eWeather cleared!")
end)

command.register("storm", function()
    server.setWeather("thunder")
    server.broadcast("§9A storm approaches…")
end)
```

---

## Loot table modification

```lua
-- server_scripts/loot.lua

-- Add a 10% chance of a diamond to creeper drops
loot.addDrop("minecraft:entities/creeper", "minecraft:diamond", 1, 0.10)

-- Remove string from spider drops
loot.removeDrop("minecraft:entities/spider", "minecraft:string")

-- Custom logic on any chest loot table
loot.modifyTable("minecraft:chests/simple_dungeon", function(ctx)
    print("Modifying dungeon chest loot…")
end)
```

---

## World explosion on command

```lua
-- server_scripts/fun.lua
command.register("boom", function(ctx)
    local p = ctx.player
    world.explode(p.pos.x, p.pos.y, p.pos.z, 4.0, false)
end)
```

---

## Fill a platform under the player

```lua
-- server_scripts/platform.lua
command.register("platform", function(ctx)
    local p = ctx.player
    local x, y, z = math.floor(p.pos.x), math.floor(p.pos.y) - 1, math.floor(p.pos.z)
    world.fill(x - 3, y, z - 3, x + 3, y, z + 3, "minecraft:glass")
    p.tell("Platform created!")
end)
```
