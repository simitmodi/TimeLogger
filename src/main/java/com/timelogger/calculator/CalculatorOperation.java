package com.timelogger.calculator;

/**
 * Explicit enumeration of unary and binary mathematical operations,
 * including precedence, associativity, and display formatting metadata.
 */
public enum CalculatorOperation {
    // Binary operations
    ADD("+", 1, false, true),
    SUBTRACT("-", 1, false, true),
    MULTIPLY("*", 2, false, true),
    DIVIDE("/", 2, false, true),
    MOD("mod", 2, false, true),
    PERCENT("%", 2, false, true),
    POWER("^", 3, true, true),
    YROOT("yroot", 3, false, true),
    LOG_BASE("logxBasey", 3, false, true),

    // Unary operations
    SIN("sin", 0, false, false),
    COS("cos", 0, false, false),
    TAN("tan", 0, false, false),
    ASIN("asin", 0, false, false),
    ACOS("acos", 0, false, false),
    ATAN("atan", 0, false, false),
    SINH("sinh", 0, false, false),
    COSH("cosh", 0, false, false),
    TANH("tanh", 0, false, false),
    ASINH("asinh", 0, false, false),
    ACOSH("acosh", 0, false, false),
    ATANH("atanh", 0, false, false),
    LN("ln", 0, false, false),
    LOG10("log", 0, false, false),
    LOG2("log2", 0, false, false),
    SQRT("sqrt", 0, false, false),
    CBRT("cbrt", 0, false, false),
    FACTORIAL("fact", 0, false, false),
    RECIPROCAL("recip", 0, false, false),
    SQUARE("sqr", 0, false, false),
    CUBE("cube", 0, false, false),
    EXP_E("exp", 0, false, false),
    POW10("pow10", 0, false, false),
    ABS("abs", 0, false, false);

    private final String symbol;
    private final int precedence;
    private final boolean rightAssociative;
    private final boolean binary;

    CalculatorOperation(String symbol, int precedence, boolean rightAssociative, boolean binary) {
        this.symbol = symbol;
        this.precedence = precedence;
        this.rightAssociative = rightAssociative;
        this.binary = binary;
    }

    public String getSymbol() {
        return symbol;
    }

    public int getPrecedence() {
        return precedence;
    }

    public boolean isRightAssociative() {
        return rightAssociative;
    }

    public boolean isBinary() {
        return binary;
    }
}
