package com.cobblestead;

import com.cobblestead.CampData.Camp;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Client -> server: the screen's button, "hand in what I carry". */
public record DeliverAll(BlockPos hall) implements CustomPacketPayload {
    public static final Type<DeliverAll> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Cobblestead.MOD_ID, "deliver"));
    static final StreamCodec<RegistryFriendlyByteBuf, DeliverAll> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, DeliverAll::hall, DeliverAll::new);

    @Override
    public Type<DeliverAll> type() {
        return TYPE;
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
            .playToClient(HallView.TYPE, HallView.CODEC, (view, context) -> com.cobblestead.client.HallScreen.show(view))
            .playToServer(TYPE, CODEC, (request, context) -> {
                if (context.player() instanceof ServerPlayer player) handle(player, request.hall());
            });
    }

    /** Never trusts the client: the player must stand at a hall their team runs. */
    public static void handle(ServerPlayer player, BlockPos hall) {
        if (!player.canInteractWithBlock(hall, 1) || player.isSpectator()) return;
        Camp camp = CampData.get(player.server).withHallAt(player.level(), hall);
        if (camp == null || !Camps.canManage(player, camp)) return;
        // Counting the camp's blocks again is only worth it when something was handed in.
        if (Camps.deliverAll(player, camp) > 0) Camps.visit(player, camp);
    }
}
