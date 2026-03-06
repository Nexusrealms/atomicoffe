package de.nexusrealms.atomicoffe.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import de.nexusrealms.atomicoffe.script.ScriptManager;
import de.nexusrealms.atomicoffe.script.ScriptPhase;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.command.permission.Permission;
import net.minecraft.command.permission.PermissionLevel;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

/**
 * Registers the {@code /atomicoffe} command tree:
 *
 * <pre>
 *   /atomicoffe reload            – reloads all server scripts
 *   /atomicoffe reload server     – reloads server_scripts/ only
 *   /atomicoffe reload startup    – warns that a restart is required
 *   /atomicoffe reload client     – reloads client_scripts/ only
 * </pre>
 *
 * <p>The command requires operator permission level 2.
 */
public class ReloadCommand {

    private ReloadCommand() {}

    /**
     * Register the command via Fabric's {@link CommandRegistrationCallback}.
     * Call this from {@code Atomicoffe.onInitialize()}.
     */
    public static void register() {
        CommandRegistrationCallback.EVENT.register(ReloadCommand::registerCommands);
    }

    private static void registerCommands(CommandDispatcher<ServerCommandSource> dispatcher,
                                         CommandRegistryAccess access,
                                         CommandManager.RegistrationEnvironment env) {
        dispatcher.register(
            CommandManager.literal("atomicoffe")
                .requires(source -> source.getPermissions().hasPermission(
                        new Permission.Level(PermissionLevel.GAMEMASTERS)))
                .then(CommandManager.literal("reload")
                    // /atomicoffe reload  → reload server scripts
                    .executes(ctx -> executeReload(ctx, ScriptPhase.SERVER))
                    // /atomicoffe reload server
                    .then(CommandManager.literal("server")
                        .executes(ctx -> executeReload(ctx, ScriptPhase.SERVER)))
                    // /atomicoffe reload startup (warns about restart requirement)
                    .then(CommandManager.literal("startup")
                        .executes(ReloadCommand::executeReloadStartup))
                    // /atomicoffe reload client
                    .then(CommandManager.literal("client")
                        .executes(ctx -> executeReload(ctx, ScriptPhase.CLIENT))))
        );
    }

    private static int executeReload(CommandContext<ServerCommandSource> ctx, ScriptPhase phase) {
        ServerCommandSource source = ctx.getSource();
        source.sendFeedback(() -> Text.literal(
                "[atomicoffe] Reloading " + phase.displayName + " scripts..."), true);
        try {
            int count = ScriptManager.INSTANCE.reload(phase);
            source.sendFeedback(() -> Text.literal(
                    "[atomicoffe] Done. " + count + " " + phase.displayName + " script(s) loaded."), true);
        } catch (Exception e) {
            source.sendError(Text.literal("[atomicoffe] Reload failed: " + e.getMessage()));
        }
        return 1;
    }

    private static int executeReloadStartup(CommandContext<ServerCommandSource> ctx) {
        ctx.getSource().sendFeedback(() -> Text.literal(
                "[atomicoffe] \u26A0 Startup scripts cannot be hot-reloaded because item/block " +
                "registration happens during mod initialization. Please restart the game."), false);
        return 0;
    }
}
