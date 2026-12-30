package com.loadtest.metrics;

public class JMeterDistributionItem {
    public JMeterDistributionItem() { this("", 0, 0, null); }
    private final String category;
    private final long count;
    private final double percentage;
    private final String color;

    public JMeterDistributionItem(String category, long count, double percentage, String color) {
        this.category = category;
        this.count = count;
        this.percentage = percentage;
        this.color = color;
    }

    public String getCategory() {
        return category;
    }

    public long getCount() {
        return count;
    }

    public double getPercentage() {
        return percentage;
    }

    public String getColor() {
        return color;
    }
}
