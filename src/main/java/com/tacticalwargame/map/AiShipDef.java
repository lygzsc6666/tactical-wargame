package com.tacticalwargame.map;

/** 地图自带的 AI 舰船（运输/护航等），第一阶段只做数据契约。 */
public class AiShipDef {

    public static final String ROLE_TRANSPORT = "TRANSPORT";
    public static final String ROLE_ESCORT = "ESCORT";

    private String id = "";
    private String classId = "transport";
    private String side = "A";
    private String role = ROLE_TRANSPORT;
    private double x;
    private double y;
    private double heading;
    private double speed = 40.0D;

    public String getId() {
        return this.id == null ? "" : this.id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getClassId() {
        return this.classId == null ? "transport" : this.classId;
    }

    public void setClassId(String classId) {
        this.classId = classId;
    }

    public String getSide() {
        return this.side == null || this.side.isEmpty() ? "A" : this.side;
    }

    public void setSide(String side) {
        this.side = side;
    }

    public String getRole() {
        return this.role == null || this.role.isEmpty() ? ROLE_TRANSPORT : this.role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public double getX() {
        return this.x;
    }

    public void setX(double x) {
        this.x = x;
    }

    public double getY() {
        return this.y;
    }

    public void setY(double y) {
        this.y = y;
    }

    public double getHeading() {
        return this.heading;
    }

    public void setHeading(double heading) {
        this.heading = heading;
    }

    public double getSpeed() {
        return this.speed;
    }

    public void setSpeed(double speed) {
        this.speed = speed;
    }
}
