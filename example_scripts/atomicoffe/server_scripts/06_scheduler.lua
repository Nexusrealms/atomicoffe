-- server_scripts/06_scheduler.lua
-- Demonstrates: schedule.after, schedule.every, schedule.cancel

-- Announce every 5 minutes (6000 ticks)
local announcerId = schedule.every(6000, function()
    server.broadcast("[Auto] " .. server.getPlayerCount() .. " player(s) online | TPS: "
        .. string.format("%.1f", server.getTps()))
end)

-- One-shot: print a startup message after 2 seconds
schedule.after(40, function()
    print("[Scheduler] Server scripts loaded and scheduler active.")
end)

-- Stop announcer if nobody is online for 5 minutes (check every minute)
schedule.every(1200, function()
    if server.getPlayerCount() == 0 then
        schedule.cancel(announcerId)
        print("[Scheduler] Cancelled announcer — server is empty.")
    end
end)
