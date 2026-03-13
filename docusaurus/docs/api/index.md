---
sidebar_position: 1
title: API Overview
---

# Atomicoffe Lua API

Atomicoffe exposes a rich Lua scripting API that lets you modify Minecraft server and client behaviour without writing a Java mod.

## Script Phases

Scripts are organised into three phases, each with its own directory inside `<gameDir>/atomicoffe/`:

| Phase | Directory | Runs On | Use For |
|-------|-----------|---------|---------|
| **Startup** | `startup_scripts/` | Mod init | Item/block registration, tags, mob effects |
| **Server** | `server_scripts/` | Server / integrated server | Recipes, commands, events, scoreboard, loot |
| **Client** | `client_scripts/` | Client | HUD, keybinds, client↔server networking |

:::tip Reloading
Run `/atomicoffe reload` in-game to re-execute server scripts without restarting. Client scripts reload with **F3+T**.
:::

## Global Symbols

Every phase has access to these globals:

| Symbol | Description |
|--------|-------------|
| [`onEvent(id, fn)`](./globals) | Register a Lua callback for a named event |
| [`print(...)`](./globals) | Log values to the mod logger |
| [`logger`](./globals) | Structured logger table (`info`, `warn`, `error`) |

## Available APIs by Phase

### Startup Phase
- [`Tags`](./tags) — Add, replace, or remove data-pack tag entries
- [`MobEffectRegistry`](./mob-effects) — Register custom status effects *(via `mob_effect.registry` event)*

### Server Phase
- [`server`](./server) — Broadcast messages, manage players, change difficulty/weather
- [`world`](./world) — Place/read blocks, spawn entities, particles, explosions
- [`command`](./command) — Register custom slash commands
- [`schedule`](./schedule) — Run Lua functions after N ticks or on a repeating interval
- [`network`](./network) — Send/receive custom packets between server and clients
- [`scoreboard`](./scoreboard) — Read and write scoreboard objectives
- [`data`](./player-data) — Persistent per-player key/value storage
- [`config`](./config) — Persistent mod configuration (JSON-backed)
- [`loot`](./loot) — Add or remove loot table entries
- *Recipes* — Add/remove crafting, smelting, and stonecutting recipes via the `recipes` event (see [`Recipes`](./recipes))

### Client Phase
- [`client`](./client) — HUD rendering, keybinds, chat messages, client networking
