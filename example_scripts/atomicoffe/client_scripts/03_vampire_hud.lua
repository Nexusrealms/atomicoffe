-- client_scripts/03_vampire_hud.lua
-- ============================================================
-- Vampire Script — Client HUD
-- Draws a blood bar in the top-right corner.
-- Renders a full-screen red vignette when blood is critically low.
-- ============================================================

-- Local state — updated by server packets
local bloodCurrent = 100
local bloodMax     = 100

-- Receive blood updates from the server
client.network.onReceiveFromServer("atomicoffe:blood_update", function(data)
    bloodCurrent = tonumber(data.blood)    or bloodCurrent
    bloodMax     = tonumber(data.bloodMax) or bloodMax
end)

-- ── HUD rendering ────────────────────────────────────────────────────────────

client.onHudRender(function(e)
    local sw = e.screenWidth
    local sh = e.screenHeight

    local pct = bloodCurrent / bloodMax  -- 0.0 – 1.0

    -- ── Bar dimensions (top-right corner) ───────────────────────────────────
    local barW    = 80   -- total bar width in pixels
    local barH    = 8
    local barX    = sw - barW - 10
    local barY    = 10
    local fillW   = math.floor(barW * pct)

    -- ── Background (dark) ───────────────────────────────────────────────────
    e.drawRect(barX - 1, barY - 1, barW + 2, barH + 2, 0xAA000000)

    -- ── Blood fill colour changes with level ─────────────────────────────────
    local fillColor
    if pct < 0.15 then
        fillColor = 0xFF550000  -- very dark red — critical
    elseif pct < 0.35 then
        fillColor = 0xFFAA0000  -- dark red — low
    elseif pct > 0.85 then
        fillColor = 0xFFFF4444  -- bright red — well-fed
    else
        fillColor = 0xFFCC1111  -- normal red
    end

    if fillW > 0 then
        e.drawRect(barX, barY, fillW, barH, fillColor)
    end

    -- ── Label ────────────────────────────────────────────────────────────────
    local label = string.format("♥ %d / %d", math.floor(bloodCurrent), bloodMax)
    e.drawText(label, barX, barY - 10, 0xFF4444)

    -- ── Critical vignette — red tinted full-screen overlay ───────────────────
    if pct < 0.15 then
        -- Pulsing alpha: oscillate between 0x10 and 0x50 using tickDelta
        local pulse = math.abs(math.sin(e.tickDelta * 0.05)) * 0x40 + 0x10
        local alpha = math.floor(pulse)
        -- Build ARGB: alpha in bits 24-31, full red in bits 16-23
        local overlayColor = (alpha * 0x1000000) + 0xFF0000
        e.drawOverlay(overlayColor)
    end
end)

print("[Vampire] HUD loaded.")
