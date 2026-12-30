package com.loadtest.metrics;

import java.util.ArrayList;
import java.util.List;

public class JMeterChartSeries {
    public JMeterChartSeries() { this("", null); }
    private final String name;
    private final List<JMeterChartPoint> points = new ArrayList<>();
    private String color;

    public JMeterChartSeries(String name) {
        this(name, null);
    }

    public JMeterChartSeries(String name, String color) {
        this.name = name;
        this.color = color;
    }

    public String getName() {
        return name;
    }

    public List<JMeterChartPoint> getPoints() {
        return points;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public void addPoint(double x, double y) {
        points.add(new JMeterChartPoint(x, y));
    }

    public void addPoint(double x, double y, String formattedX) {
        points.add(new JMeterChartPoint(x, y, formattedX));
    }
}
