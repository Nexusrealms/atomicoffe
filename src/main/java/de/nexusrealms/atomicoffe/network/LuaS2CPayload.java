package de.nexusrealms.atomicoffe.network;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server → Client payload carrying a Lua channel name and a JSON-encoded
 * string that is decoded back to a Lua table on the receiving end.
 *
 * <pre>
 *   atomicoffe:lua_s2c  { channel: String, json: String }
 * </pre>
 */
public record LuaS2CPayload(String channel, String json) implements CustomPayload {

    public static final CustomPayload.Id<LuaS2CPayload> ID =
            new CustomPayload.Id<>(Identifier.of("atomicoffe", "lua_s2c"));

    public static final PacketCodec<PacketByteBuf, LuaS2CPayload> CODEC =
            PacketCodec.tuple(
                    PacketCodecs.STRING, LuaS2CPayload::channel,
                    PacketCodecs.STRING, LuaS2CPayload::json,
                    LuaS2CPayload::new
            );

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
