package de.nexusrealms.atomicoffe.network;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client → Server payload carrying a Lua channel name and a JSON-encoded
 * string that is decoded back to a Lua table on the receiving end.
 *
 * <pre>
 *   atomicoffe:lua_c2s  { channel: String, json: String }
 * </pre>
 */
public record LuaC2SPayload(String channel, String json) implements CustomPayload {

    public static final CustomPayload.Id<LuaC2SPayload> ID =
            new CustomPayload.Id<>(Identifier.of("atomicoffe", "lua_c2s"));

    public static final PacketCodec<PacketByteBuf, LuaC2SPayload> CODEC =
            PacketCodec.tuple(
                    PacketCodecs.STRING, LuaC2SPayload::channel,
                    PacketCodecs.STRING, LuaC2SPayload::json,
                    LuaC2SPayload::new
            );

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
