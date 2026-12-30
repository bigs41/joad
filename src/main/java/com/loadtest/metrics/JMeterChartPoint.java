package com.loadtest.metrics;

public class JMeterChartPoint {
    public JMeterChartPoint() { this(0, 0, null); }
    private final double x;
    private final double y;
    private final String formattedX;

    public JMeterChartPoint(double x, double y) {
        this(x, y, null);
    }

    public JMeterChartPoint(double x, double y, String formattedX) {
        this.x = x;
        this.y = y;
        this.formattedX = formattedX;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public String getFormattedX() {
        return formattedX;
    }
}
