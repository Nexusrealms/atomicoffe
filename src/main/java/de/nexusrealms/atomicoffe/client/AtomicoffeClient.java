package de.nexusrealms.atomicoffe.client;

import de.nexusrealms.atomicoffe.api.ClientAPI;
import de.nexusrealms.atomicoffe.event.LuaEventBus;
import de.nexusrealms.atomicoffe.network.LuaS2CPayload;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import de.nexusrealms.atomicoffe.script.ScriptManager;
import de.nexusrealms.atomicoffe.script.ScriptPhase;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AtomicoffeClient implements ClientModInitializer {

    private static final Logger LOGGER = LoggerFactory.getLogger("atomicoffe/client-init");

    @Override
    public void onInitializeClient() {
        LOGGER.info("[atomicoffe] Initializing client Lua scripts...");

        // Register the global S2C receiver so server→client packets reach Lua scripts.
        // Must be registered before scripts run so handlers are in place.
        ClientPlayNetworking.registerGlobalReceiver(LuaS2CPayload.ID,
                (payload, ctx) -> ClientAPI.handleS2CPacket(payload.channel(), payload.json()));

        // Build a dedicated runtime for the CLIENT phase.
        // ClientAPI must be injected before loadPhaseIntoRuntime because it
        // requires @Environment(EnvType.CLIENT) classes. All other shared globals
        // (GlobalAPI, config, resources) are injected inside loadPhaseIntoRuntime.
        LuaRuntime runtime = new LuaRuntime(LuaEventBus.INSTANCE);
        ClientAPI.inject(runtime);

        ScriptManager.INSTANCE.loadPhaseIntoRuntime(ScriptPhase.CLIENT, runtime);
    }
}

