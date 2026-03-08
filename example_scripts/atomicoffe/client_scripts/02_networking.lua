-- client_scripts/02_networking.lua
-- Client-side networking — receive packets from the server and send packets back

-- Display a chat notification when the server sends a greeting
client.network.onReceiveFromServer("atomicoffe:greet", function(data)
    client.sendMessage("[AtomicOffe] " .. tostring(data.message))
end)

-- Show a broadcast message from any player
client.network.onReceiveFromServer("atomicoffe:broadcast", function(data)
    client.sendMessage("[" .. tostring(data.from) .. "] " .. tostring(data.message))
end)

-- Press R to send a hello packet to the server
client.registerKeybind("atomicoffe.hello", "KEY_R", function()
    client.network.sendToServer("atomicoffe:hello_server", {
        greeting = "Hello from " .. client.getPlayer().name,
    })
end)
