package dev.saintsandsins;

import com.google.gson.JsonElement;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Two packets carry everything. Server to client: a UI update (sync, faction, dialogue, quest) with a JSON body.
 * Client to server: an action (pick_faction, quest_view, quest_accept, quest_complete, quest_abandon), which the
 * server checks before doing anything, so a modified client cannot cheat quests.
 */
public final class Net {
    private Net() {}

    private static final int MAX = 1 << 19;

    public record Ui(String kind, String json) implements CustomPayload {
        public static final Id<Ui> ID = new Id<>(SaintsAndSins.id("ui"));
        public static final PacketCodec<RegistryByteBuf, Ui> CODEC = PacketCodec.of(
                (u, b) -> { b.writeString(u.kind); b.writeByteArray(pack(u.json)); },
                b -> new Ui(b.readString(), unpack(b.readByteArray(MAX))));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record Act(String action, String a, String b, int entity) implements CustomPayload {
        public static final Id<Act> ID = new Id<>(SaintsAndSins.id("act"));
        public static final PacketCodec<RegistryByteBuf, Act> CODEC = PacketCodec.of(
                (x, b) -> { b.writeString(x.action); b.writeString(x.a); b.writeString(x.b); b.writeVarInt(x.entity); },
                b -> new Act(b.readString(), b.readString(), b.readString(), b.readVarInt()));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** UI bodies are deflated: the item definitions alone run past half a million characters. */
    static byte[] pack(String s) {
        var out = new java.io.ByteArrayOutputStream();
        try (var z = new java.util.zip.DeflaterOutputStream(out)) { z.write(s.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
        catch (java.io.IOException e) { throw new RuntimeException(e); }
        return out.toByteArray();
    }

    static String unpack(byte[] b) {
        try (var z = new java.util.zip.InflaterInputStream(new java.io.ByteArrayInputStream(b))) { return new String(z.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
        catch (java.io.IOException e) { throw new RuntimeException(e); }
    }

    static void init() {
        PayloadTypeRegistry.playS2C().register(Ui.ID, Ui.CODEC);
        PayloadTypeRegistry.playC2S().register(Act.ID, Act.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Act.ID, (p, ctx) ->
                ctx.server().execute(() -> QuestService.act(ctx.player(), p.action(), p.a(), p.b(), p.entity())));
    }

    public static void ui(ServerPlayerEntity p, String kind, JsonElement body) {
        if (ServerPlayNetworking.canSend(p, Ui.ID)) ServerPlayNetworking.send(p, new Ui(kind, body.toString()));
    }
}
