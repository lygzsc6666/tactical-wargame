package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 双方选图状态同步（每个玩家收到时 selfIsA 指向自己那一侧）。 */
public class S2CSyncMapSelectionPacket {

    private final String mapIdA;
    private final String mapNameA;
    private final String mapIdB;
    private final String mapNameB;
    private final boolean bothSelected;
    private final boolean selfIsA;

    public S2CSyncMapSelectionPacket(String mapIdA, String mapNameA, String mapIdB, String mapNameB,
                                     boolean bothSelected, boolean selfIsA) {
        this.mapIdA = mapIdA == null ? "" : mapIdA;
        this.mapNameA = mapNameA == null ? "" : mapNameA;
        this.mapIdB = mapIdB == null ? "" : mapIdB;
        this.mapNameB = mapNameB == null ? "" : mapNameB;
        this.bothSelected = bothSelected;
        this.selfIsA = selfIsA;
    }

    public S2CSyncMapSelectionPacket(FriendlyByteBuf buf) {
        this.mapIdA = buf.readUtf(64);
        this.mapNameA = buf.readUtf(128);
        this.mapIdB = buf.readUtf(64);
        this.mapNameB = buf.readUtf(128);
        this.bothSelected = buf.readBoolean();
        this.selfIsA = buf.readBoolean();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.mapIdA, 64);
        buf.writeUtf(this.mapNameA, 128);
        buf.writeUtf(this.mapIdB, 64);
        buf.writeUtf(this.mapNameB, 128);
        buf.writeBoolean(this.bothSelected);
        buf.writeBoolean(this.selfIsA);
    }

    public String mapIdA() {
        return this.mapIdA;
    }

    public String mapNameA() {
        return this.mapNameA;
    }

    public String mapIdB() {
        return this.mapIdB;
    }

    public String mapNameB() {
        return this.mapNameB;
    }

    public boolean bothSelected() {
        return this.bothSelected;
    }

    public boolean selfIsA() {
        return this.selfIsA;
    }

    public String ownMapId() {
        return this.selfIsA ? this.mapIdA : this.mapIdB;
    }

    public String opponentMapId() {
        return this.selfIsA ? this.mapIdB : this.mapIdA;
    }

    /** 双方是否选了同一张图（客户端只用于按钮可用性与提示）。 */
    public boolean sameMapSelected() {
        return !this.mapIdA.isEmpty() && this.mapIdA.equals(this.mapIdB);
    }

    public String ownMapName() {
        return this.selfIsA ? this.mapNameA : this.mapNameB;
    }

    public String opponentMapName() {
        return this.selfIsA ? this.mapNameB : this.mapNameA;
    }

    public static void handle(S2CSyncMapSelectionPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleSyncMapSelection(
                        msg.ownMapId(), msg.ownMapName(),
                        msg.opponentMapId(), msg.opponentMapName(),
                        msg.bothSelected(), msg.sameMapSelected())));
        ctx.setPacketHandled(true);
    }
}
