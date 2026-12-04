package com.tacticalwargame.client;

import com.tacticalwargame.network.packet.S2C_SyncShipCatalogPacket;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户端舰船目录：服务端下发的当前国家型号（modelId / displayName / classDisplayName / pointCost）。
 */
public final class CatalogClientState {

    private static String nationId = "";
    private static String nationName = "";
    private static final Map<String, S2C_SyncShipCatalogPacket.Entry> MODELS = new LinkedHashMap<>();

    private CatalogClientState() {
    }

    public static void apply(String nationId, String nationName, List<S2C_SyncShipCatalogPacket.Entry> entries) {
        CatalogClientState.nationId = nationId == null ? "" : nationId;
        CatalogClientState.nationName = nationName == null ? "" : nationName;
        MODELS.clear();
        if (entries != null) {
            for (S2C_SyncShipCatalogPacket.Entry entry : entries) {
                MODELS.put(entry.modelId(), entry);
            }
        }
    }

    public static String nationId() {
        return nationId;
    }

    public static String nationName() {
        return nationName;
    }

    public static boolean isEmpty() {
        return MODELS.isEmpty();
    }

    public static List<S2C_SyncShipCatalogPacket.Entry> models() {
        return new ArrayList<>(MODELS.values());
    }

    public static S2C_SyncShipCatalogPacket.Entry get(String modelId) {
        return modelId == null ? null : MODELS.get(modelId);
    }

    public static int pointCost(String modelId) {
        S2C_SyncShipCatalogPacket.Entry entry = get(modelId);
        return entry == null ? 0 : entry.pointCost();
    }

    public static String classId(String modelId) {
        S2C_SyncShipCatalogPacket.Entry entry = get(modelId);
        return entry == null ? "" : entry.classId();
    }

    public static String displayName(String modelId) {
        S2C_SyncShipCatalogPacket.Entry entry = get(modelId);
        return entry == null ? modelId : entry.displayName();
    }
}
