package com.tacticalwargame.map;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/**
 * 一个岛屿：世界坐标系下的多边形顶点。
 * Gson 可以直接读写 {@link Point2D.Double} 的公有 x / y 字段。
 */
public class IslandData {

    private String id = "";
    private List<Point2D.Double> points = new ArrayList<>();

    public IslandData() {
    }

    public IslandData(String id, List<Point2D.Double> points) {
        this.id = id;
        this.points = points;
    }

    public String getId() {
        return this.id == null ? "" : this.id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public List<Point2D.Double> getPoints() {
        if (this.points == null) {
            this.points = new ArrayList<>();
        }
        return this.points;
    }

    public void setPoints(List<Point2D.Double> points) {
        this.points = points == null ? new ArrayList<>() : points;
    }

    public boolean isValid() {
        return this.points != null && this.points.size() >= 3;
    }

    /** 计算多边形面积（鞋带公式，单位：世界坐标平方），用于估算岛屿大小。 */
    public double area() {
        List<Point2D.Double> pts = getPoints();
        if (pts.size() < 3) {
            return 0.0D;
        }
        double sum = 0.0D;
        for (int i = 0; i < pts.size(); i++) {
            Point2D.Double a = pts.get(i);
            Point2D.Double b = pts.get((i + 1) % pts.size());
            sum += a.x * b.y - b.x * a.y;
        }
        return Math.abs(sum) * 0.5D;
    }

    @Override
    public String toString() {
        return "IslandData{" + this.id + ", points=" + getPoints().size() + "}";
    }
}
