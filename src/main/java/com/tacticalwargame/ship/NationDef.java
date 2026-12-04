package com.tacticalwargame.ship;

import java.util.ArrayList;
import java.util.List;

/** 一个国家（一个 JSON 文件）：修正 + 分类 + 型号。 */
public class NationDef {

    private String nationId = "";
    private String nationName = "";
    private ShipModifiers modifiers = new ShipModifiers();
    private List<ShipClassDef> classes = new ArrayList<>();
    private List<ShipModelDef> models = new ArrayList<>();

    public String getNationId() {
        return this.nationId == null ? "" : this.nationId;
    }

    public void setNationId(String nationId) {
        this.nationId = nationId;
    }

    public String getNationName() {
        return this.nationName == null ? "" : this.nationName;
    }

    public void setNationName(String nationName) {
        this.nationName = nationName;
    }

    public ShipModifiers getModifiers() {
        if (this.modifiers == null) {
            this.modifiers = new ShipModifiers();
        }
        return this.modifiers;
    }

    public void setModifiers(ShipModifiers modifiers) {
        this.modifiers = modifiers;
    }

    public List<ShipClassDef> getClasses() {
        if (this.classes == null) {
            this.classes = new ArrayList<>();
        }
        return this.classes;
    }

    public void setClasses(List<ShipClassDef> classes) {
        this.classes = classes;
    }

    public List<ShipModelDef> getModels() {
        if (this.models == null) {
            this.models = new ArrayList<>();
        }
        return this.models;
    }

    public void setModels(List<ShipModelDef> models) {
        this.models = models;
    }

    public ShipClassDef findClass(String classId) {
        for (ShipClassDef def : getClasses()) {
            if (def.getClassId().equals(classId)) {
                return def;
            }
        }
        return null;
    }

    public ShipModelDef findModel(String modelId) {
        for (ShipModelDef def : getModels()) {
            if (def.getModelId().equals(modelId)) {
                return def;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return this.nationId + "(" + getClasses().size() + " classes, " + getModels().size() + " models)";
    }
}
