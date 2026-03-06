package de.nexusrealms.atomicoffe.script;

/**
 * Represents a phase of Lua script execution, each mapping to a dedicated
 * scripts directory inside {@code <gameDir>/atomicoffe/}.
 */
public enum ScriptPhase {

    /** Runs during mod initialization – used for item/block registration. */
    STARTUP("startup_scripts", "Startup"),

    /** Runs on the server/integrated server – used for recipes and events. */
    SERVER("server_scripts", "Server"),

    /** Runs on the client – used for HUD, keybinds, and client events. */
    CLIENT("client_scripts", "Client");

    /** Sub-directory name inside {@code <gameDir>/atomicoffe/}. */
    public final String directory;

    /** Human-readable label used in log and feedback messages. */
    public final String displayName;

    ScriptPhase(String directory, String displayName) {
        this.directory = directory;
        this.displayName = displayName;
    }
}
