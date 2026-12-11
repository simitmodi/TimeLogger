package com.timelogger.calculator;

/**
 * Typed key events for the GATE Scientific Calculator.
 * Core logic routes exclusively through these keys rather than UI button labels.
 */
public enum CalculatorKey {
    // Digits and decimal
    DIGIT_0, DIGIT_1, DIGIT_2, DIGIT_3, DIGIT_4,
    DIGIT_5, DIGIT_6, DIGIT_7, DIGIT_8, DIGIT_9,
    DECIMAL,

    // Editing & Clear
    BACKSPACE,
    CLEAR,
    NEGATE,
    EXP_SCI,

    // Constants
    PI,
    E,

    // Binary Operators
    ADD,
    SUBTRACT,
    MULTIPLY,
    DIVIDE,
    MOD,
    PERCENT,
    POWER,      // x^y
    YROOT,      // y-th root of x
    LOG_BASE,   // log_y(x)

    // Unary Scientific Functions
    SIN, COS, TAN,
    ASIN, ACOS, ATAN,
    SINH, COSH, TANH,
    ASINH, ACOSH, ATANH,
    LN, LOG10, LOG2,
    SQRT, CBRT,
    FACTORIAL,
    RECIPROCAL,
    SQUARE, CUBE,
    EXP_E,      // e^x
    POW10,      // 10^x
    ABS,

    // Grouping & Evaluation
    OPEN_PAREN,
    CLOSE_PAREN,
    EQUALS,

    // Memory
    MC, MR, MS, M_PLUS, M_MINUS,

    // Angle Mode
    MODE_DEG, MODE_RAD
}
