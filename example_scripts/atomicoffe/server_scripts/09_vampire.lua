-- server_scripts/09_vampire.lua
-- ============================================================
-- Vampire Script — Server Side
-- Blood system persisted via PlayerDataAPI.
-- Synced to the client every 2 seconds so the HUD can render.
-- ============================================================

-- Config
local BLOOD_MAX        = 100
local BLOOD_DRAIN_RATE = 0.05    -- blood lost per tick (1 per second at 20 TPS)
local BLOOD_ON_HIT     = 8       -- restored when landing a melee/projectile hit
local SYNC_INTERVAL    = 40      -- send HUD update every 40 ticks (2 seconds)

-- Per-player tick counters stored locally (reset on reload)
local tickCounters = {}

-- ── Helpers ──────────────────────────────────────────────────────────────────

local function getBlood(player)
    local v = data.get(player.uuid, "blood")
    if type(v) ~= "number" then return BLOOD_MAX end
    return math.max(0, math.min(BLOOD_MAX, v))
end

local function setBlood(player, amount)
    amount = math.max(0, math.min(BLOOD_MAX, amount))
    data.set(player.uuid, "blood", amount)
end

local function syncHUD(player, blood)
    network.sendToPlayer(player, "atomicoffe:blood_update", {
        blood    = blood,
        bloodMax = BLOOD_MAX,
    })
end

local function applyBloodEffects(player, blood)
    local pct = blood / BLOOD_MAX

    if pct < 0.15 then
        -- Critically low: nausea + weakness + show "You need blood!" actionbar
        player.addEffect("minecraft:nausea",   60, 0)
        player.addEffect("minecraft:weakness", 60, 1)
        player.sendActionBar("§4⚠ Blood critically low! Feed now!")

    elseif pct < 0.35 then
        -- Low: weakness only
        player.removeEffect("minecraft:nausea")
        player.addEffect("minecraft:weakness", 60, 0)
        player.sendActionBar("§c♥ Blood running low...")

    elseif pct > 0.85 then
        -- Well-fed: bloodlust bonus
        player.removeEffect("minecraft:weakness")
        player.removeEffect("minecraft:nausea")
        player.addEffect("atomicoffe:bloodlust", 60, 0)

    else
        -- Normal: clear debuffs
        player.removeEffect("minecraft:nausea")
        player.removeEffect("minecraft:weakness")
        player.removeEffect("atomicoffe:bloodlust")
    end
end

-- ── Events ───────────────────────────────────────────────────────────────────

-- Drain blood every tick and sync to client periodically
onEvent("player.tick", function(ctx)
    local p  = ctx.player
    local id = p.uuid

    tickCounters[id] = (tickCounters[id] or 0) + 1

    -- Drain blood each tick
    local blood = getBlood(p) - BLOOD_DRAIN_RATE
    setBlood(p, blood)
    blood = getBlood(p)  -- re-read clamped value

    -- Apply effects and sync on interval
    if tickCounters[id] % SYNC_INTERVAL == 0 then
        applyBloodEffects(p, blood)
        syncHUD(p, blood)
    end

    -- Starvation damage when fully depleted
    if blood <= 0 and tickCounters[id] % 100 == 0 then
        p.setHealth(math.max(1, p.getHealth() - 2))
    end
end)

-- Restore blood when the player attacks a living entity
onEvent("entity.hurt", function(ctx)
    -- ctx.attacker contains the player who dealt the hit (may be nil for non-player damage)
    if ctx.attacker == nil then return end

    local p = ctx.attacker
    local blood = getBlood(p) + BLOOD_ON_HIT
    setBlood(p, blood)
    -- Immediately sync the gain
    syncHUD(p, getBlood(p))
end)

-- Initialize blood for new players
onEvent("player.joined", function(ctx)
    local p = ctx.player
    local blood = getBlood(p)
    -- Give full blood on first join
    if blood >= BLOOD_MAX then
        setBlood(p, BLOOD_MAX)
    end
    syncHUD(p, getBlood(p))
    p.tell("§8[Vampire] Your blood level: " .. math.floor(getBlood(p)) .. "/" .. BLOOD_MAX)
end)

-- Receive a "feed" request from the client (e.g. right-clicked a blood vial)
network.onReceive("atomicoffe:feed", function(player, data)
    local amount = tonumber(data.amount) or 20
    setBlood(player, getBlood(player) + amount)
    syncHUD(player, getBlood(player))
end)

print("[Vampire] Server blood system loaded.")
