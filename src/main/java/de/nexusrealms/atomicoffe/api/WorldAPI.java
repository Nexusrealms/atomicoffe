package de.nexusrealms.atomicoffe.api;

import de.nexusrealms.atomicoffe.Atomicoffe;
import de.nexusrealms.atomicoffe.script.LuaRuntime;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;

import java.util.function.Supplier;

/**
 * Lua global {@code world} — server-side world interaction.
 *
 * <p>All operations default to the overworld.  Use {@code world.inDimension(id)}
 * to get an equivalent table targeting any loaded dimension:
 * <pre>
 *   world.setBlock(x, y, z, "minecraft:stone")
 *   world.getBlock(x, y, z)  -- "minecraft:stone"
 *   world.spawnEntity("minecraft:creeper", x, y, z)
 *   world.spawnParticle("minecraft:flame", x, y, z, count)
 *   world.getTime()           -- long
 *   world.getTimeOfDay()      -- int  (0-23999)
 *   world.setTimeOfDay(ticks)
 *   world.getDimension()      -- "minecraft:overworld" | ...
 *   world.getDimensions()     -- table of all loaded dimension ids
 *   world.inDimension("minecraft:the_nether").setBlock(x, y, z, "minecraft:netherrack")
 * </pre>
 */
public class WorldAPI {

    public static void inject(LuaRuntime runtime) {
        // Build the default (overworld-scoped) table
        LuaTable world = buildTable(WorldAPI::getOverworld);

        // world.getDimensions() -- table of all loaded dimension ids
        world.set("getDimensions", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                MinecraftServer srv = Atomicoffe.currentServer;
                if (srv == null) return new LuaTable();
                LuaTable list = new LuaTable();
                int i = 1;
                for (ServerWorld w : srv.getWorlds()) {
                    list.set(i++, LuaValue.valueOf(w.getRegistryKey().getValue().toString()));
                }
                return list;
            }
        });

        // world.inDimension(dimId) -- returns a world table scoped to that dimension
        world.set("inDimension", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue dimId) {
                String id = dimId.checkjstring();
                Supplier<ServerWorld> worldFn = () -> {
                    MinecraftServer srv = Atomicoffe.currentServer;
                    if (srv == null) return null;
                    for (ServerWorld w : srv.getWorlds()) {
                        if (w.getRegistryKey().getValue().toString().equals(id)) return w;
                    }
                    return null;
                };
                return buildTable(worldFn);
            }
        });

        runtime.setGlobal("world", world);
    }

    // -----------------------------------------------------------------------
    // Table factory — produces the full world API table for the given world supplier
    // -----------------------------------------------------------------------

    private static LuaTable buildTable(Supplier<ServerWorld> worldFn) {
        LuaTable world = new LuaTable();

        // world.setBlock(x, y, z, blockId)
        world.set("setBlock", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                ServerWorld sw = worldFn.get();
                if (sw == null) return LuaNil.NIL;
                int x = args.checkint(1), y = args.checkint(2), z = args.checkint(3);
                String id = args.checkjstring(4);
                net.minecraft.block.Block block = Registries.BLOCK.get(Identifier.of(id));
                sw.setBlockState(new BlockPos(x, y, z), block.getDefaultState());
                return LuaNil.NIL;
            }
        });

        // world.getBlock(x, y, z) -- string
        world.set("getBlock", new ThreeArgFunction() {
            @Override
            public LuaValue call(LuaValue x, LuaValue y, LuaValue z) {
                ServerWorld sw = worldFn.get();
                if (sw == null) return LuaNil.NIL;
                BlockPos pos = new BlockPos(x.checkint(), y.checkint(), z.checkint());
                Identifier id = Registries.BLOCK.getId(sw.getBlockState(pos).getBlock());
                return LuaString.valueOf(id.toString());
            }
        });

        // world.spawnEntity(typeId, x, y, z)
        world.set("spawnEntity", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                ServerWorld sw = worldFn.get();
                if (sw == null) return LuaNil.NIL;
                Identifier entityId = Identifier.of(args.checkjstring(1));
                double x = args.checkdouble(2), y = args.checkdouble(3), z = args.checkdouble(4);
                EntityType<?> type = Registries.ENTITY_TYPE.get(entityId);
                net.minecraft.entity.Entity entity = type.create(sw, SpawnReason.COMMAND);
                if (entity != null) {
                    entity.setPosition(x, y, z);
                    sw.spawnEntity(entity);
                }
                return LuaNil.NIL;
            }
        });

        // world.spawnParticle(particleId, x, y, z, count)
        world.set("spawnParticle", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                ServerWorld sw = worldFn.get();
                if (sw == null) return LuaNil.NIL;
                String particleId = args.checkjstring(1);
                double x = args.checkdouble(2), y = args.checkdouble(3), z = args.checkdouble(4);
                int count = args.optint(5, 1);
                ParticleEffect particle = resolveParticle(particleId);
                if (particle != null) {
                    sw.spawnParticles(particle, x, y, z, count, 0.0, 0.0, 0.0, 0.0);
                }
                return LuaNil.NIL;
            }
        });

        // world.getTime() -- total world time (long as int in Lua)
        world.set("getTime", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                ServerWorld sw = worldFn.get();
                if (sw == null) return LuaInteger.valueOf(0);
                return LuaInteger.valueOf((int)(sw.getTime() & 0x7FFFFFFFL));
            }
        });

        // world.getTimeOfDay() -- 0..23999
        world.set("getTimeOfDay", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                ServerWorld sw = worldFn.get();
                if (sw == null) return LuaInteger.valueOf(0);
                return LuaInteger.valueOf((int)(sw.getTimeOfDay() % 24000L));
            }
        });

        // world.setTimeOfDay(ticks)
        world.set("setTimeOfDay", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue ticks) {
                ServerWorld sw = worldFn.get();
                if (sw != null) sw.setTimeOfDay(ticks.checklong());
                return LuaNil.NIL;
            }
        });

        // world.getDimension() -- "minecraft:overworld"
        world.set("getDimension", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                ServerWorld sw = worldFn.get();
                if (sw == null) return LuaNil.NIL;
                return LuaString.valueOf(sw.getRegistryKey().getValue().toString());
            }
        });

        // world.isRaining() -- boolean
        world.set("isRaining", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                ServerWorld sw = worldFn.get();
                if (sw == null) return LuaBoolean.FALSE;
                return LuaBoolean.valueOf(sw.isRaining());
            }
        });

        // world.playSound(soundId, x, y, z [, volume [, pitch]])
        world.set("playSound", new VarArgFunction() {
            @Override public Varargs invoke(Varargs args) {
                ServerWorld sw = worldFn.get();
                if (sw == null) return LuaNil.NIL;
                String id     = args.checkjstring(1);
                double x      = args.checkdouble(2);
                double y      = args.checkdouble(3);
                double z      = args.checkdouble(4);
                float  volume = (float) args.optdouble(5, 1.0);
                float  pitch  = (float) args.optdouble(6, 1.0);
                SoundEvent soundEvent = SoundEvent.of(Identifier.of(id));
                sw.playSound(null, x, y, z, RegistryEntry.of(soundEvent),
                        SoundCategory.MASTER, volume, pitch, 0L);
                return LuaNil.NIL;
            }
        });

        // world.explode(x, y, z, power [, createFire])
        world.set("explode", new VarArgFunction() {
            @Override public Varargs invoke(Varargs args) {
                ServerWorld sw = worldFn.get();
                if (sw == null) return LuaNil.NIL;
                double  x     = args.checkdouble(1);
                double  y     = args.checkdouble(2);
                double  z     = args.checkdouble(3);
                float   power = (float) args.checkdouble(4);
                boolean fire  = args.optboolean(5, false);
                sw.createExplosion(null, x, y, z, power, fire,
                        World.ExplosionSourceType.TNT);
                return LuaNil.NIL;
            }
        });

        // world.fill(x1, y1, z1, x2, y2, z2, blockId)  -- max 64 000 blocks
        world.set("fill", new VarArgFunction() {
            @Override public Varargs invoke(Varargs args) {
                ServerWorld sw = worldFn.get();
                if (sw == null) return LuaNil.NIL;
                int x1 = args.checkint(1), y1 = args.checkint(2), z1 = args.checkint(3);
                int x2 = args.checkint(4), y2 = args.checkint(5), z2 = args.checkint(6);
                String id = args.checkjstring(7);
                net.minecraft.block.BlockState state =
                        Registries.BLOCK.get(Identifier.of(id)).getDefaultState();
                int minX = Math.min(x1,x2), maxX = Math.max(x1,x2);
                int minY = Math.min(y1,y2), maxY = Math.max(y1,y2);
                int minZ = Math.min(z1,z2), maxZ = Math.max(z1,z2);
                long volume = (long)(maxX-minX+1) * (maxY-minY+1) * (maxZ-minZ+1);
                if (volume > 64_000) {
                    Atomicoffe.LOGGER.warn("[WorldAPI] fill: region too large ({} blocks, max 64000)", volume);
                    return LuaNil.NIL;
                }
                BlockPos.Mutable mut = new BlockPos.Mutable();
                for (int bx = minX; bx <= maxX; bx++)
                    for (int by = minY; by <= maxY; by++)
                        for (int bz = minZ; bz <= maxZ; bz++)
                            sw.setBlockState(mut.set(bx, by, bz), state);
                return LuaNil.NIL;
            }
        });

        return world;
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private static ServerWorld getOverworld() {
        MinecraftServer server = Atomicoffe.currentServer;
        return server == null ? null : server.getOverworld();
    }

    /** Resolves a particle ID string to its {@link ParticleEffect} from the registry. */
    private static ParticleEffect resolveParticle(String id) {
        try {
            Identifier particleId = Identifier.of(id);
            net.minecraft.particle.ParticleType<?> type = Registries.PARTICLE_TYPE.get(particleId);
            if (type instanceof ParticleEffect effect) {
                return effect;
            }
            return ParticleTypes.FLAME;
        } catch (Exception e) {
            return ParticleTypes.FLAME;
        }
    }
}
