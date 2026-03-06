package de.nexusrealms.atomicoffe.event;

import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.ZeroArgFunction;

/**
 * Wraps a {@link Entity} in a {@link LuaTable} for use in entity-related events.
 *
 * <p>Exposed fields &amp; methods inside the Lua {@code entity} table:
 * <pre>
 *   entity.type     → string (e.g. "minecraft:zombie")
 *   entity.uuid     → string
 *   entity.pos      → {x, y, z}
 *   entity.kill()   → KillsKill the entity
 *   entity.discard()→ remove the entity from the world without drops
 * </pre>
 */
public class EntityEventContext {

    private EntityEventContext() {}

    /**
     * Build the context table with an {@code entity} key.
     */
    public static LuaTable buildContext(Entity entity) {
        LuaTable ctx = new LuaTable();

        LuaTable entityTable = new LuaTable();
        entityTable.set("type", LuaValue.valueOf(
                Registries.ENTITY_TYPE.getId(entity.getType()).toString()));
        entityTable.set("uuid", LuaValue.valueOf(entity.getUuidAsString()));

        LuaTable pos = new LuaTable();
        pos.set("x", LuaValue.valueOf(entity.getX()));
        pos.set("y", LuaValue.valueOf(entity.getY()));
        pos.set("z", LuaValue.valueOf(entity.getZ()));
        entityTable.set("pos", pos);

        entityTable.set("kill", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                entity.kill(entity.getEntityWorld() instanceof net.minecraft.server.world.ServerWorld sw ? sw : null);
                return LuaValue.NIL;
            }
        });

        entityTable.set("discard", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                entity.discard();
                return LuaValue.NIL;
            }
        });

        ctx.set("entity", entityTable);
        return ctx;
    }
}
