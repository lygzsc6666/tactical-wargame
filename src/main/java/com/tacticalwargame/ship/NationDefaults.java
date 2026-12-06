package com.tacticalwargame.ship;

import java.util.LinkedHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Map;

/**
 * 国家基础数据（写在 jar 里）：国家 id、名称、修正、舰级与目视距离。
 * JSON 只提供 models（武备、航速、尺寸等），不再定义国家本身。
 */
public final class NationDefaults {

    private static String prefixModels(String json, String prefix) {
        String out = prefixField(json, "modelId", prefix);
        return prefixField(out, "parentModelId", prefix);
    }

    private static String prefixField(String json, String field, String prefix) {
        Matcher m = Pattern.compile("\"" + field + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(sb, "\"" + field + "\":\"" + prefix + "$1\"");
        }
        m.appendTail(sb);
        return sb.toString();
    }
    private static String readBundled(String path) {
        try (java.io.InputStream in = NationDefaults.class.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            return null;
        }
    }

    private NationDefaults() {
    }

    public static Map<String, NationDef> allById() {
        Map<String, NationDef> out = new LinkedHashMap<>();
        String baseJson = readBundled("/assets/tactical_wargame/defaults/ships_ijn.json");
        if (baseJson == null || baseJson.isBlank()) {
            baseJson = ShipCatalog.defaultSampleJson();
        }

        NationDef ijn = ShipCatalog.gson().fromJson(baseJson, NationDef.class);
        ijn.setNationId("ijn");
        ijn.setNationName("大日本帝国海军");
        out.put("ijn", ijn);

        String usnBundled = readBundled("/assets/tactical_wargame/defaults/ships_usn.json");
        if (usnBundled != null && !usnBundled.isBlank()) {
            NationDef usn = ShipCatalog.gson().fromJson(usnBundled, NationDef.class);
            usn.setNationId("usn");
            out.put("usn", usn);
        } else {
        String usnJson = baseJson
                .replace("\"nationId\":\"ijn\"", "\"nationId\":\"usn\"")
                .replace("\"nationId\": \"ijn\"", "\"nationId\": \"usn\"")
                .replace("大日本帝国海军", "美国海军")
                .replace("\"baseVisualRange\":35000", "\"baseVisualRange\":32000")
                .replace("\"baseVisualRange\": 35000", "\"baseVisualRange\": 32000")
                .replace("\"nightVisionRange\":17500", "\"nightVisionRange\":16000")
                .replace("\"nightVisionRange\": 17500", "\"nightVisionRange\": 16000");
        NationDef usnClone = ShipCatalog.gson().fromJson(prefixModels(usnJson, "usn_"), NationDef.class);
        usnClone.setNationId("usn");
        usnClone.setNationName("美国海军");
        out.put("usn", usnClone);
        }

        String kmsBundled = readBundled("/assets/tactical_wargame/defaults/ships_kms.json");
        if (kmsBundled != null && !kmsBundled.isBlank()) {
            NationDef kms = ShipCatalog.gson().fromJson(kmsBundled, NationDef.class);
            kms.setNationId("kms");
            out.put("kms", kms);
        } else {
        String kmsJson = baseJson
                .replace("\"nationId\":\"ijn\"", "\"nationId\":\"kms\"")
                .replace("\"nationId\": \"ijn\"", "\"nationId\": \"kms\"")
                .replace("大日本帝国海军", "德国海军");
        NationDef kmsClone = ShipCatalog.gson().fromJson(prefixModels(kmsJson, "kms_"), NationDef.class);
        kmsClone.setNationId("kms");
        kmsClone.setNationName("德国海军");
        out.put("kms", kmsClone);
        }
        return out;
    }
}
