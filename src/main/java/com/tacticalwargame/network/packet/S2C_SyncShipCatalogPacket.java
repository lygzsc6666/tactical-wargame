package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 下发当前玩家可选国家的舰船型号（只含 UI 需要的四个字段）。
 */
public class S2C_SyncShipCatalogPacket {

    /** 单个型号的精简视图。 */
    public static class Entry {
        private final String modelId;
        private final String displayName;
        private final String classId;
        private final String classDisplayName;
        private final int pointCost;
        private final List<String> weaponLines;

        public Entry(String modelId, String displayName, String classId,
                     String classDisplayName, int pointCost, List<String> weaponLines) {
            this.modelId = modelId;
            this.displayName = displayName;
            this.classId = classId;
            this.classDisplayName = classDisplayName;
            this.pointCost = pointCost;
            this.weaponLines = weaponLines == null ? new ArrayList<>() : weaponLines;
        }

        public String modelId() {
            return this.modelId;
        }

        public String displayName() {
            return this.displayName;
        }

        public String classId() {
            return this.classId;
        }

        public String classDisplayName() {
            return this.classDisplayName;
        }

        public int pointCost() {
            return this.pointCost;
        }

        public List<String> weaponLines() {
            return this.weaponLines;
        }
    }

    private final String nationId;
    private final String nationName;
    private final List<Entry> models;

    public S2C_SyncShipCatalogPacket(String nationId, String nationName, List<Entry> models) {
        this.nationId = nationId;
        this.nationName = nationName;
        this.models = models == null ? new ArrayList<>() : models;
    }

    public S2C_SyncShipCatalogPacket(FriendlyByteBuf buf) {
        this.nationId = buf.readUtf(64);
        this.nationName = buf.readUtf(128);
        int count = buf.readVarInt();
        List<Entry> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String modelId = buf.readUtf(64);
            String displayName = buf.readUtf(128);
            String classId = buf.readUtf(64);
            String classDisplayName = buf.readUtf(128);
            int pointCost = buf.readVarInt();
            int weaponCount = buf.readVarInt();
            List<String> weaponLines = new ArrayList<>(weaponCount);
            for (int w = 0; w < weaponCount; w++) {
                weaponLines.add(buf.readUtf(128));
            }
            list.add(new Entry(modelId, displayName, classId, classDisplayName,
                    pointCost, weaponLines));
        }
        this.models = list;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.nationId, 64);
        buf.writeUtf(this.nationName, 128);
        buf.writeVarInt(this.models.size());
        for (Entry entry : this.models) {
            buf.writeUtf(entry.modelId(), 64);
            buf.writeUtf(entry.displayName(), 128);
            buf.writeUtf(entry.classId(), 64);
            buf.writeUtf(entry.classDisplayName(), 128);
            buf.writeVarInt(entry.pointCost());
            buf.writeVarInt(entry.weaponLines().size());
            for (String line : entry.weaponLines()) {
                buf.writeUtf(line, 128);
            }
        }
    }

    public String nationId() {
        return this.nationId;
    }

    public String nationName() {
        return this.nationName;
    }

    public List<Entry> models() {
        return this.models;
    }

    public static void handle(S2C_SyncShipCatalogPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleSyncShipCatalog(
                        msg.nationId(), msg.nationName(), msg.models())));
        ctx.setPacketHandled(true);
    }
}
