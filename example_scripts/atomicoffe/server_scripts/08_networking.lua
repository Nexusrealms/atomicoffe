-- server_scripts/08_networking.lua
-- Custom server→client and client→server messaging

-- Send a greeting packet to a player when they join
onEvent("player.joined", function(player)
    network.sendToPlayer(player, "atomicoffe:greet", {
        message = "Welcome, " .. player.name .. "!",
        serverTime = os.time(),
    })
end)

-- React to a client-side packet (client sends this when "R" is pressed in 02_networking.lua)
network.onReceive("atomicoffe:hello_server", function(player, data)
    print("[server] Received hello from " .. player.name .. ": " .. tostring(data.greeting))
    -- Echo back to all players
    network.sendToAll("atomicoffe:broadcast", {
        from    = player.name,
        message = data.greeting,
    })
end)
