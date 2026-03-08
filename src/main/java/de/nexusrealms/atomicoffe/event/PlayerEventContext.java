package de.nexusrealms.atomicoffe.event;

import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameMode;
import net.minecraft.world.TeleportTarget;
import net.minecraft.util.math.Vec3d;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.*;

/**
 * Wraps a {@link ServerPlayerEntity} in a {@link LuaTable} that scripts can
 * inspect and interact with.
 *
 * <p>Exposed fields &amp; methods inside the Lua {@code player} table:
 * <pre>
 *   player.name                       → string
 *   player.uuid                       → string
 *   player.pos                        → {x, y, z}
 *   player.gamemode                   → string
 *   player.getHealth()                → number
 *   player.getMaxHealth()             → number
 *   player.setHealth(hp)
 *   player.getFoodLevel()             → int
 *   player.setFoodLevel(food)
 *   player.getSaturation()            → number
 *   player.setSaturation(sat)
 *   player.getXpLevel()               → int
 *   player.addXp(amount)
 *   player.setXpLevel(level)
 *   player.getMainHandItem()          → string (item id)
 *   player.give(itemId, count)
 *   player.clearInventory()
 *   player.teleport(x, y, z)
 *   player.setGamemode(mode)
 *   player.grantAdvancement(id)
 *   player.revokeAdvancement(id)
 *   player.tell(message)
 *   player.sendTitle(title, subtitle, fadeIn, stay, fadeOut)
 *   player.kick(reason)
 * </pre>
 */
public class PlayerEventContext {

    private PlayerEventContext() {}

    /** Build a Lua table representing {@code player}. */
    public static LuaTable buildContext(ServerPlayerEntity player) {
        LuaTable ctx = new LuaTable();
        LuaTable t = new LuaTable();

        // ── Identity ─────────────────────────────────────────────────────────
        t.set("name",     LuaValue.valueOf(player.getName().getString()));
        t.set("uuid",     LuaValue.valueOf(player.getUuidAsString()));
        t.set("gamemode", LuaValue.valueOf(player.interactionManager.getGameMode().asString()));

        LuaTable pos = new LuaTable();
        pos.set("x", LuaValue.valueOf(player.getX()));
        pos.set("y", LuaValue.valueOf(player.getY()));
        pos.set("z", LuaValue.valueOf(player.getZ()));
        t.set("pos", pos);

        // ── Health ───────────────────────────────────────────────────────────
        t.set("getHealth", new ZeroArgFunction() {
            @Override public LuaValue call() { return LuaValue.valueOf(player.getHealth()); }
        });
        t.set("getMaxHealth", new ZeroArgFunction() {
            @Override public LuaValue call() { return LuaValue.valueOf(player.getMaxHealth()); }
        });
        t.set("setHealth", new OneArgFunction() {
            @Override public LuaValue call(LuaValue hp) {
                player.setHealth((float) hp.checkdouble()); return LuaValue.NIL;
            }
        });

        // ── Hunger / saturation ──────────────────────────────────────────────
        t.set("getFoodLevel", new ZeroArgFunction() {
            @Override public LuaValue call() {
                return LuaValue.valueOf(player.getHungerManager().getFoodLevel());
            }
        });
        t.set("setFoodLevel", new OneArgFunction() {
            @Override public LuaValue call(LuaValue food) {
                player.getHungerManager().setFoodLevel(food.checkint()); return LuaValue.NIL;
            }
        });
        t.set("getSaturation", new ZeroArgFunction() {
            @Override public LuaValue call() {
                return LuaValue.valueOf(player.getHungerManager().getSaturationLevel());
            }
        });
        t.set("setSaturation", new OneArgFunction() {
            @Override public LuaValue call(LuaValue sat) {
                player.getHungerManager().setSaturationLevel((float) sat.checkdouble());
                return LuaValue.NIL;
            }
        });

        // ── XP ───────────────────────────────────────────────────────────────
        t.set("getXpLevel", new ZeroArgFunction() {
            @Override public LuaValue call() { return LuaValue.valueOf(player.experienceLevel); }
        });
        t.set("addXp", new OneArgFunction() {
            @Override public LuaValue call(LuaValue amount) {
                player.addExperience(amount.checkint()); return LuaValue.NIL;
            }
        });
        t.set("setXpLevel", new OneArgFunction() {
            @Override public LuaValue call(LuaValue level) {
                player.setExperienceLevel(level.checkint());
                player.setExperiencePoints(0);
                return LuaValue.NIL;
            }
        });

        // ── Inventory ────────────────────────────────────────────────────────
        t.set("getMainHandItem", new ZeroArgFunction() {
            @Override public LuaValue call() {
                ItemStack stack = player.getMainHandStack();
                if (stack.isEmpty()) return LuaValue.valueOf("minecraft:air");
                return LuaValue.valueOf(Registries.ITEM.getId(stack.getItem()).toString());
            }
        });
        t.set("give", new TwoArgFunction() {
            @Override public LuaValue call(LuaValue itemId, LuaValue count) {
                net.minecraft.item.Item item = Registries.ITEM.get(Identifier.of(itemId.checkjstring()));
                player.giveOrDropStack(new ItemStack(item, count.optint(1)));
                return LuaValue.NIL;
            }
        });
        t.set("clearInventory", new ZeroArgFunction() {
            @Override public LuaValue call() { player.getInventory().clear(); return LuaValue.NIL; }
        });

        // ── Movement ─────────────────────────────────────────────────────────
        t.set("teleport", new VarArgFunction() {
            @Override public Varargs invoke(Varargs args) {
                double x = args.checkdouble(1), y = args.checkdouble(2), z = args.checkdouble(3);
                player.teleportTo(new TeleportTarget(
                        player.getEntityWorld(),
                        new Vec3d(x, y, z),
                        Vec3d.ZERO,
                        player.getYaw(),
                        player.getPitch(),
                        TeleportTarget.NO_OP
                ));
                return LuaValue.NIL;
            }
        });

        // ── Game mode ────────────────────────────────────────────────────────
        t.set("setGamemode", new OneArgFunction() {
            @Override public LuaValue call(LuaValue mode) {
                GameMode gm = GameMode.byId(mode.checkjstring(), GameMode.SURVIVAL);
                player.changeGameMode(gm);
                return LuaValue.NIL;
            }
        });

        // ── Advancements ─────────────────────────────────────────────────────
        t.set("grantAdvancement", new OneArgFunction() {
            @Override public LuaValue call(LuaValue advId) {
                grantOrRevoke(player, advId.checkjstring(), true); return LuaValue.NIL;
            }
        });
        t.set("revokeAdvancement", new OneArgFunction() {
            @Override public LuaValue call(LuaValue advId) {
                grantOrRevoke(player, advId.checkjstring(), false); return LuaValue.NIL;
            }
        });

        // ── Status effects ────────────────────────────────────────────────────
        // player.addEffect(effectId, durationTicks, amplifier)
        // e.g. player.addEffect("minecraft:slowness", 200, 2)
        t.set("addEffect", new VarArgFunction() {
            @Override public Varargs invoke(Varargs args) {
                String effectId = args.checkjstring(1);
                int duration    = args.optint(2, 200);   // default 10 seconds
                int amplifier   = args.optint(3, 0);     // 0 = level I
                Identifier id   = Identifier.of(effectId);
                Registries.STATUS_EFFECT.getEntry(id).ifPresent(entry ->
                        player.addStatusEffect(new StatusEffectInstance(entry, duration, amplifier)));
                return LuaValue.NIL;
            }
        });
        // player.removeEffect(effectId)
        t.set("removeEffect", new OneArgFunction() {
            @Override public LuaValue call(LuaValue idVal) {
                Identifier id = Identifier.of(idVal.checkjstring());
                Registries.STATUS_EFFECT.getEntry(id).ifPresent(player::removeStatusEffect);
                return LuaValue.NIL;
            }
        });
        // player.getEffects() → table of {id, duration, amplifier}
        t.set("getEffects", new ZeroArgFunction() {
            @Override public LuaValue call() {
                LuaTable list = new LuaTable();
                int i = 1;
                for (StatusEffectInstance eff : player.getStatusEffects()) {
                    LuaTable entry = new LuaTable();
                    String effId = eff.getEffectType().getKey()
                            .map(k -> k.getValue().toString())
                            .orElse("unknown");
                    entry.set("id",        LuaValue.valueOf(effId));
                    entry.set("duration",  LuaValue.valueOf(eff.getDuration()));
                    entry.set("amplifier", LuaValue.valueOf(eff.getAmplifier()));
                    list.set(i++, entry);
                }
                return list;
            }
        });

        // ── Messaging ────────────────────────────────────────────────────────
        t.set("tell", new OneArgFunction() {
            @Override public LuaValue call(LuaValue msg) {
                player.sendMessage(Text.literal(msg.tojstring())); return LuaValue.NIL;
            }
        });
        // player.sendActionBar(text)  — shows above the hotbar (no chat log)
        t.set("sendActionBar", new OneArgFunction() {
            @Override public LuaValue call(LuaValue msg) {
                player.sendMessage(Text.literal(msg.tojstring()), true);
                return LuaValue.NIL;
            }
        });
        t.set("sendTitle", new VarArgFunction() {
            @Override public Varargs invoke(Varargs args) {
                String title    = args.optjstring(1, "");
                String subtitle = args.optjstring(2, "");
                int fadeIn  = args.optint(3, 10);
                int stay    = args.optint(4, 70);
                int fadeOut = args.optint(5, 20);
                player.networkHandler.sendPacket(new TitleFadeS2CPacket(fadeIn, stay, fadeOut));
                player.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(subtitle)));
                player.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(title)));
                return LuaValue.NIL;
            }
        });
        t.set("kick", new OneArgFunction() {
            @Override public LuaValue call(LuaValue reason) {
                player.networkHandler.disconnect(Text.literal(reason.tojstring()));
                return LuaValue.NIL;
            }
        });

        ctx.set("player", t);
        return ctx;
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static void grantOrRevoke(ServerPlayerEntity player, String rawId, boolean grant) {
        MinecraftServer server = de.nexusrealms.atomicoffe.Atomicoffe.currentServer;
        if (server == null) return;
        Identifier id = Identifier.of(rawId);
        server.getAdvancementLoader().getAdvancements().forEach(entry -> {
            if (entry.id().equals(id)) {
                entry.value().criteria().keySet().forEach(criterion -> {
                    if (grant) {
                        player.getAdvancementTracker().grantCriterion(entry, criterion);
                    } else {
                        player.getAdvancementTracker().revokeCriterion(entry, criterion);
                    }
                });
            }
        });
    }
}
