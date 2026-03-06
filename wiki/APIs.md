# APIs Reference

## Global Functions (all phases)

| Function | Description |
|----------|-------------|
| `print(msg)` | Prints to the server console / log |
| `log.info(msg)` | Logger info level |
| `log.warn(msg)` | Logger warn level |
| `log.error(msg)` | Logger error level |
| `onEvent(name, fn)` | Register an event handler |

---

## player context

Returned as `ctx.player` in any player event.

| Member | Type | Description |
|--------|------|-------------|
| `.name` | string | Player name |
| `.uuid` | string | Player UUID |
| `.gamemode` | string | `"survival"` / `"creative"` / `"adventure"` / `"spectator"` |
| `.pos.x/y/z` | number | Current position |
| `.getHealth()` | number | Current health (0–max) |
| `.getMaxHealth()` | number | Max health |
| `.setHealth(hp)` | — | Set health |
| `.getFoodLevel()` | int | Food level (0–20) |
| `.setFoodLevel(food)` | — | Set food level |
| `.getSaturation()` | number | Saturation level |
| `.setSaturation(sat)` | — | Set saturation |
| `.getXpLevel()` | int | XP level |
| `.addXp(amount)` | — | Add XP points |
| `.setXpLevel(level)` | — | Set XP level (resets points to 0) |
| `.getMainHandItem()` | string | Item ID in main hand |
| `.give(itemId, count)` | — | Give item (drops if inventory full) |
| `.clearInventory()` | — | Clear entire inventory |
| `.teleport(x, y, z)` | — | Teleport within current dimension |
| `.setGamemode(mode)` | — | Change game mode |
| `.grantAdvancement(id)` | — | Grant all criteria of an advancement |
| `.revokeAdvancement(id)` | — | Revoke all criteria of an advancement |
| `.tell(msg)` | — | Send chat message to player |
| `.sendTitle(title, sub, fadeIn, stay, fadeOut)` | — | Show title screen |
| `.kick(reason)` | — | Disconnect player |

---

## `server` (SERVER phase)

| Member | Description |
|--------|-------------|
| `server.broadcast(msg)` | Send chat message to all players |
| `server.getPlayers()` | Table of all online player contexts |
| `server.getPlayer(name)` | Player context by name, or nil |
| `server.getPlayerCount()` | Number of online players |
| `server.runCommand(cmd)` | Execute a server command |
| `server.getDifficulty()` | `"peaceful"/"easy"/"normal"/"hard"` |
| `server.setDifficulty(name)` | Set difficulty |
| `server.setWeather(type)` | `"clear"`, `"rain"`, or `"thunder"` |
| `server.getMotd()` | Server MOTD string |
| `server.getTps()` | Current TPS (0–20) |

---

## `world` (SERVER phase)

| Member | Description |
|--------|-------------|
| `world.setBlock(x,y,z, id)` | Set block at position |
| `world.getBlock(x,y,z)` | Get block ID string at position |
| `world.spawnEntity(id, x,y,z)` | Spawn entity by type ID |
| `world.spawnParticle(id, x,y,z, count)` | Spawn particles |
| `world.playSound(id, x,y,z [,vol [,pitch]])` | Play sound at position |
| `world.explode(x,y,z, power [,fire])` | Create explosion |
| `world.fill(x1,y1,z1,x2,y2,z2, id)` | Fill region with block (max 64 000) |
| `world.getTime()` | Total world time (long) |
| `world.getTimeOfDay()` | Time of day (0–23999) |
| `world.setTimeOfDay(ticks)` | Set time of day |
| `world.getDimension()` | Current dimension ID |
| `world.isRaining()` | boolean |

---

## `schedule` (SERVER + CLIENT phase)

| Member | Description |
|--------|-------------|
| `schedule.after(ticks, fn)` | Run `fn` once after N ticks |
| `schedule.every(ticks, fn) → id` | Run `fn` every N ticks, returns task id |
| `schedule.cancel(id)` | Cancel a repeating task |
| `schedule.clear()` | Cancel all pending tasks |

---

## `scoreboard` (SERVER phase)

| Member | Description |
|--------|-------------|
| `scoreboard.get(player, obj)` | Get score, or nil |
| `scoreboard.set(player, obj, value)` | Set score |
| `scoreboard.add(player, obj, delta) → int` | Increment score, returns new value |
| `scoreboard.reset(player, obj)` | Reset score |
| `scoreboard.createObjective(name, displayName)` | Create a dummy objective |
| `scoreboard.getObjectives() → table` | List all objective names |

---

## `data` (SERVER + CLIENT phase)

Per-player persistent JSON storage at `atomicoffe/playerdata/<uuid>.json`.

| Member | Description |
|--------|-------------|
| `data.set(uuid, key, value)` | Store a value |
| `data.get(uuid, key)` | Retrieve a value (or nil) |
| `data.has(uuid, key)` | boolean |
| `data.delete(uuid, key)` | Remove a key |
| `data.getAll(uuid)` | Table of all stored key/value pairs |
| `data.clear(uuid)` | Wipe all data for this player |

---

## `config` (all phases)

Persistent key/value store at `atomicoffe/config.json`.

| Member | Description |
|--------|-------------|
| `config.get(key)` | Read value |
| `config.set(key, value)` | Write value |
| `config.has(key)` | boolean |
| `config.delete(key)` | Remove key |
| `config.save()` | Force flush to disk |

---

## `resources` (all phases)

| Member | Description |
|--------|-------------|
| `resources.assetsPath` | Absolute path to `atomicoffe/assets/` |
| `resources.dataPath` | Absolute path to `atomicoffe/data/` |
| `resources.exists(path)` | boolean |
| `resources.read(path)` | Read file as string |
| `resources.write(path, content)` | Write string to file |
| `resources.list(path)` | Table of filenames in directory |

---

## `loot` (SERVER phase)

| Member | Description |
|--------|-------------|
| `loot.addDrop(tableId, itemId, count, chance)` | Add item to loot table |
| `loot.removeDrop(tableId, itemId)` | Remove item from loot table |
| `loot.modifyTable(tableId, fn)` | Listen for full table modification |

---

## `command` (STARTUP + SERVER phase)

| Member | Description |
|--------|-------------|
| `command.register(name, fn)` | Register a `/name` command |

---

## `client` (CLIENT phase)

| Member | Description |
|--------|-------------|
| `client.onHudRender(fn)` | Register HUD render callback |
| `client.registerKeybind(id, key, fn)` | Register a keybind |
| `client.sendMessage(msg)` | Send chat message as the local player |
| `client.getPlayer()` | Local player info table |

---

## `Recipes` (STARTUP + SERVER phase)

| Member | Description |
|--------|-------------|
| `Recipes.addShaped(id, pattern, keys, result, count)` | Add shaped crafting recipe |
| `Recipes.addShapeless(id, inputs, result, count)` | Add shapeless recipe |
| `Recipes.remove(id)` | Remove a recipe by ID |

---

## `ItemRegistry` / `BlockRegistry` (STARTUP phase)

```lua
ItemRegistry.create("modid:item_name", { maxCount = 64, rarity = "common" })
BlockRegistry.create("modid:block_name", { hardness = 1.5, resistance = 6.0 })
```
