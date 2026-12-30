package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class ConditionRule {
    public enum Join { AND, OR }

    public enum Operator {
        EQ("Eq"), NE("NEq"), LT("LT"), LE("LTE"), GT("GT"), GE("GTE"),
        CONTAINS("Contains"), NOT_CONTAINS("NContains");

        private final String label;

        Operator(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private Join join = Join.AND;
    private Operator operator = Operator.EQ;
    private String left;
    private String right;

    public ConditionRule() {}

    public ConditionRule(ConditionRule source) {
        join = source.join;
        operator = source.operator;
        left = source.left;
        right = source.right;
    }

    public Join getJoin() { return join; }
    public void setJoin(Join join) { this.join = join == null ? Join.AND : join; }

    public Operator getOperator() { return operator; }
    public void setOperator(Operator operator) { this.operator = operator == null ? Operator.EQ : operator; }

    public String getLeft() { return left; }
    public void setLeft(String left) { this.left = left == null || left.isEmpty() ? null : left; }

    public String getRight() { return right; }
    public void setRight(String right) { this.right = right; }
}
