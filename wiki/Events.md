# Events Reference

Register event handlers with `onEvent(name, function(ctx) ... end)`.

All events fire with a **context table** (`ctx`). The contents of `ctx` depend on the event.

---

## Lifecycle Events

### `server.started`
Fires when the server/world finishes loading.
```lua
onEvent("server.started", function()
    server.broadcast("Server is up!")
end)
```

### `server.stopping`
Fires just before the server shuts down.

### `item.registry`
Fires during startup — register item components here.

### `block.registry`
Fires during startup — register block components here.

---

## Player Events

All player events expose `ctx.player` — see [APIs → player context](APIs.md#player-context).

### `player.logged_in`
Player joins the server.

### `player.logged_out`
Player leaves the server.

### `player.break_block`
Player breaks a block.
```lua
onEvent("player.break_block", function(ctx)
    print(ctx.player.name .. " broke " .. ctx.block.id)
end)
```

### `player.death`
Player dies. Extra fields on `ctx`:
| Field | Type | Description |
|-------|------|-------------|
| `ctx.damage` | number | Damage amount that killed the player |
| `ctx.source` | string | Damage source ID (e.g. `"fall"`, `"mob"`) |

### `player.respawn`
Player respawns. Extra fields:
| Field | Type | Description |
|-------|------|-------------|
| `ctx.alive` | boolean | `true` if this was a bed/anchor respawn (not death) |

### `player.chat`
Player sends a chat message.
| Field | Type | Description |
|-------|------|-------------|
| `ctx.message` | string | The raw message text |

---

## Entity Events

### `entity.spawned`
Any entity loads into the world. Context has:
| Field | Type | Description |
|-------|------|-------------|
| `ctx.entity.type` | string | Entity type ID |
| `ctx.entity.uuid` | string | Entity UUID |

### `entity.killed`
A living entity kills another entity.
| Field | Type | Description |
|-------|------|-------------|
| `ctx.killer` | table | Entity context of the killer |
| `ctx.killed` | table | Entity context of the victim |
| `ctx.player` | table | Player context if killer was a player (else nil) |

---

## Item Events

### `item.used`
A player right-clicks/uses an item.
| Field | Type | Description |
|-------|------|-------------|
| `ctx.item` | string | Item ID (e.g. `"minecraft:golden_apple"`) |
| `ctx.hand` | string | `"main_hand"` or `"off_hand"` |
