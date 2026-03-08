package de.nexusrealms.atomicoffe;

import de.nexusrealms.atomicoffe.api.CommandAPI;
import de.nexusrealms.atomicoffe.api.LootAPI;
import de.nexusrealms.atomicoffe.api.NetworkAPI;
import de.nexusrealms.atomicoffe.api.RecipeAPI;
import de.nexusrealms.atomicoffe.api.SchedulerAPI;
import de.nexusrealms.atomicoffe.command.ReloadCommand;
import de.nexusrealms.atomicoffe.network.LuaC2SPayload;
import de.nexusrealms.atomicoffe.network.LuaS2CPayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import de.nexusrealms.atomicoffe.event.BlockEventContext;
import de.nexusrealms.atomicoffe.event.EntityEventContext;
import de.nexusrealms.atomicoffe.event.LuaEventBus;
import de.nexusrealms.atomicoffe.event.PlayerEventContext;
import de.nexusrealms.atomicoffe.resource.ScriptResourceLoader;
import de.nexusrealms.atomicoffe.script.ScriptManager;
import de.nexusrealms.atomicoffe.script.ScriptPhase;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Atomicoffe implements ModInitializer {

    public static final String MOD_ID = "atomicoffe";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** Reference to the running server; null when no server is active. */
    public static MinecraftServer currentServer = null;

    /**
     * Set to true after we trigger the one-shot resource reload on first startup
     * so we don't enter an infinite reload loop.
     */
    private static boolean initialRecipeReloadDone = false;

    @Override
    public void onInitialize() {
        LOGGER.info("[atomicoffe] Initializing Lua scripting engine...");

        // 1. Ensure asset/data directories exist
        ScriptResourceLoader.ensureDirs();

        // 2. Register the Fabric loot-modify hook
        LootAPI.registerFabricEvents();

        // 3. Register the Brigadier command callback
        CommandAPI.registerCommandCallback();

        // 4. Register custom networking payload types (must happen before any packet is sent)
        NetworkAPI.registerPayloadTypes();

        // 5. Load startup scripts
        ScriptManager.INSTANCE.loadPhase(ScriptPhase.STARTUP);
        LuaEventBus.INSTANCE.fire("item.registry");
        LuaEventBus.INSTANCE.fire("block.registry");
        LuaEventBus.INSTANCE.fire("fluid.registry");
        LuaEventBus.INSTANCE.fire("mob_effect.registry");
        LuaEventBus.INSTANCE.fire("creative_tab.registry");

        // 6. Register the /atomicoffe reload command
        ReloadCommand.register();

        // 7. Wire Fabric events → LuaEventBus
        registerFabricEvents();

        LOGGER.info("[atomicoffe] Lua scripting engine ready.");
    }

    // -----------------------------------------------------------------------
    // Fabric event → Lua bridge
    // -----------------------------------------------------------------------

    private void registerFabricEvents() {
        // server.started
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            currentServer = server;
            ScriptManager.INSTANCE.loadPhase(ScriptPhase.SERVER);
            LuaEventBus.INSTANCE.fire("server.started");

            // On the very first startup, RecipeManagerMixin fires before server
            // scripts have run, so pendingAdditions is empty at that point.
            // Trigger a one-shot resource reload so apply() runs again now that
            // scripts have had a chance to queue their recipes.
            RecipeAPI recipeAPI = ScriptManager.INSTANCE.getRecipeAPI();
            if (!initialRecipeReloadDone && recipeAPI.hasPending()) {
                initialRecipeReloadDone = true;
                LOGGER.info("[atomicoffe] Queued recipes detected on first startup — triggering resource reload to apply them.");
                server.execute(() -> server.reloadResources(server.getDataPackManager().getEnabledIds()));
            }
        });

        // end.data_pack_reload — re-run server scripts so recipes are re-queued
        // for the NEXT reload cycle (apply() already ran before this event fires).
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (success) {
                LOGGER.info("[atomicoffe] Data pack reload complete — re-running server scripts to re-queue recipes.");
                ScriptManager.INSTANCE.reload(ScriptPhase.SERVER);
            }
        });

        // server.stopping
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            LuaEventBus.INSTANCE.fire("server.stopping");
            currentServer = null;
        });

        // server tick → scheduler
        ServerTickEvents.END_SERVER_TICK.register(SchedulerAPI::tickServer);

        // player.logged_in
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            LuaTable ctx = PlayerEventContext.buildContext(handler.player);
            LuaEventBus.INSTANCE.fire("player.logged_in", ctx);
        });

        // player.logged_out
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            LuaTable ctx = PlayerEventContext.buildContext(handler.player);
            LuaEventBus.INSTANCE.fire("player.logged_out", ctx);
        });

        // player.break_block
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayerEntity sp) {
                LuaTable ctx = BlockEventContext.buildContext(sp, state, pos);
                LuaEventBus.INSTANCE.fire("player.break_block", ctx);
            }
        });

        // player.respawn — fires after a player respawns (death or bed/anchor)
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            LuaTable ctx = PlayerEventContext.buildContext(newPlayer);
            ctx.set("alive", LuaValue.valueOf(alive));
            LuaEventBus.INSTANCE.fire("player.respawn", ctx);
        });

        // player.death — can be cancelled by returning false from Lua handler
        // NOTE: We always allow death; scripts listen via onEvent("player.death")
        ServerPlayerEvents.ALLOW_DEATH.register((player, damageSource, damageAmount) -> {
            LuaTable ctx = PlayerEventContext.buildContext(player);
            ctx.set("damage", LuaValue.valueOf(damageAmount));
            ctx.set("source", LuaValue.valueOf(damageSource.getType().msgId()));
            LuaEventBus.INSTANCE.fire("player.death", ctx);
            return true; // always allow; scripts can use kick/teleport to intercept
        });

        // player.chat
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
            LuaTable ctx = PlayerEventContext.buildContext(sender);
            ctx.set("message", LuaValue.valueOf(message.getContent().getString()));
            LuaEventBus.INSTANCE.fire("player.chat", ctx);
        });

        // entity.spawned
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            LuaTable ctx = EntityEventContext.buildContext(entity);
            LuaEventBus.INSTANCE.fire("entity.spawned", ctx);
        });

        // entity.killed — fired when a living entity kills another entity
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, killer, killedEntity, damageSource) -> {
            LuaTable ctx = new LuaTable();
            ctx.rawset(LuaValue.valueOf("killer"), EntityEventContext.buildContext(killer));
            ctx.rawset(LuaValue.valueOf("killed"), EntityEventContext.buildContext(killedEntity));
            // If killer is a player, also expose player context
            if (killer instanceof ServerPlayerEntity sp) {
                LuaTable playerCtx = PlayerEventContext.buildContext(sp);
                ctx.rawset(LuaValue.valueOf("player"), playerCtx.rawget(LuaValue.valueOf("player")));
            }
            LuaEventBus.INSTANCE.fire("entity.killed", ctx);
        });

        // item.used — fired when a player uses/right-clicks an item
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (player instanceof ServerPlayerEntity sp) {
                LuaTable ctx = PlayerEventContext.buildContext(sp);
                ctx.set(LuaValue.valueOf("hand"), LuaValue.valueOf(hand.name().toLowerCase()));
                ctx.set(LuaValue.valueOf("item"), LuaValue.valueOf(
                        net.minecraft.registry.Registries.ITEM.getId(
                                sp.getStackInHand(hand).getItem()).toString()));
                LuaEventBus.INSTANCE.fire("item.used", ctx);
            }
            return ActionResult.PASS;
        });

        // block.right_clicked — fired when a player right-clicks a block face
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (player instanceof ServerPlayerEntity sp) {
                LuaTable ctx = BlockEventContext.buildContext(
                        sp, world.getBlockState(hitResult.getBlockPos()), hitResult.getBlockPos());
                ctx.set("hand", LuaValue.valueOf(hand.name().toLowerCase()));
                LuaEventBus.INSTANCE.fire("block.right_clicked", ctx);
            }
            return ActionResult.PASS;
        });

        // block.left_clicked — fired when a player attacks (left-clicks) a block
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (player instanceof ServerPlayerEntity sp) {
                LuaTable ctx = BlockEventContext.buildContext(
                        sp, world.getBlockState(pos), pos);
                ctx.set("hand",      LuaValue.valueOf(hand.name().toLowerCase()));
                ctx.set("direction", LuaValue.valueOf(direction.name().toLowerCase()));
                LuaEventBus.INSTANCE.fire("block.left_clicked", ctx);
            }
            return ActionResult.PASS;
        });

        // entity.hurt — cancellable via returning false from Lua handler
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            LuaTable ctx = EntityEventContext.buildContext(entity);
            ctx.set("damage", LuaValue.valueOf(amount));
            ctx.set("source", LuaValue.valueOf(source.getType().msgId()));
            return LuaEventBus.INSTANCE.fireCancellable("entity.hurt", ctx);
        });

        // entity.death — cancellable via returning false from Lua handler
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            LuaTable ctx = EntityEventContext.buildContext(entity);
            ctx.set("damage", LuaValue.valueOf(amount));
            ctx.set("source", LuaValue.valueOf(source.getType().msgId()));
            return LuaEventBus.INSTANCE.fireCancellable("entity.death", ctx);
        });

        // level.loaded / level.unloaded — fires for every dimension
        ServerWorldEvents.LOAD.register((server, world) -> {
            LuaTable ctx = new LuaTable();
            ctx.set("dimension", LuaValue.valueOf(world.getRegistryKey().getValue().toString()));
            LuaEventBus.INSTANCE.fire("level.loaded", ctx);
        });
        ServerWorldEvents.UNLOAD.register((server, world) -> {
            LuaTable ctx = new LuaTable();
            ctx.set("dimension", LuaValue.valueOf(world.getRegistryKey().getValue().toString()));
            LuaEventBus.INSTANCE.fire("level.unloaded", ctx);
        });

        // server.tick — fires once at the end of every server tick
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            LuaEventBus.INSTANCE.fire("server.tick");
        });

        // level.tick — fires once per world (dimension) per tick
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerWorld w : server.getWorlds()) {
                LuaTable ctx = new LuaTable();
                ctx.set("dimension", LuaValue.valueOf(w.getRegistryKey().getValue().toString()));
                LuaEventBus.INSTANCE.fire("level.tick", ctx);
            }
        });

        // player.tick — fires for each online player every tick
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                LuaTable ctx = PlayerEventContext.buildContext(p);
                LuaEventBus.INSTANCE.fire("player.tick", ctx);
            }
        });
    }
}

