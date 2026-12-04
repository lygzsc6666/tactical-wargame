package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.MapReloadService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端请求地图列表；服务端会顺便热加载一次目录，再把最新列表回发。
 * 因此选图界面的“刷新地图列表”按钮与首次打开是同一路径。
 */
public class C2SRequestMapsPacket {

    public C2SRequestMapsPacket() {
    }

    public C2SRequestMapsPacket(FriendlyByteBuf buf) {
    }

    public void encode(FriendlyByteBuf buf) {
    }

    public static void handle(C2SRequestMapsPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender == null) {
                return;
            }
            MapReloadService.reloadAndSend(sender.server, sender);
        });
        ctx.setPacketHandled(true);
    }
}
