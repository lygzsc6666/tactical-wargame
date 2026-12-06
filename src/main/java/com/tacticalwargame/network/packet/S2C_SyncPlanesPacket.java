package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 同步水上侦察机位置/状态（每个玩家一份，mine 区分敌我）。 */
public class S2C_SyncPlanesPacket {

    public static class Entry {
        private final int id;
        private final double x;
        private final double y;
        private final boolean high;
        private final int remainTicks;
        private final boolean mine;

        public Entry(int id, double x, double y, boolean high, int remainTicks, boolean mine) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.high = high;
            this.remainTicks = remainTicks;
            this.mine = mine;
        }

        public int id() { return this.id; }
        public double x() { return this.x; }
        public double y() { return this.y; }
        public boolean high() { return this.high; }
        public int remainTicks() { return this.remainTicks; }
        public boolean mine() { return this.mine; }
    }

    private final List<Entry> planes;

    public S2C_SyncPlanesPacket(List<Entry> planes) {
        this.planes = planes == null ? new ArrayList<>() : planes;
    }

    public S2C_SyncPlanesPacket(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<Entry> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new Entry(buf.readVarInt(), buf.readDouble(), buf.readDouble(),
                    buf.readBoolean(), buf.readVarInt(), buf.readBoolean()));
        }
        this.planes = list;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.planes.size());
        for (Entry e : this.planes) {
            buf.writeVarInt(e.id());
            buf.writeDouble(e.x());
            buf.writeDouble(e.y());
            buf.writeBoolean(e.high());
            buf.writeVarInt(e.remainTicks());
            buf.writeBoolean(e.mine());
        }
    }

    public List<Entry> planes() {
        return this.planes;
    }

    public static void handle(S2C_SyncPlanesPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> ClientPacketHandlers.handlePlanes(msg.planes()));
        ctx.setPacketHandled(true);
    }
}
