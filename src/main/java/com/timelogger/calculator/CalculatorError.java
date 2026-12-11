package com.timelogger.calculator;

/**
 * Central typed error model for all calculator domain, syntax, and range failures.
 * Prevents IEEE-754 Infinity/NaN leakage into the UI.
 */
public enum CalculatorError {
    NONE(""),
    DIVIDE_BY_ZERO("Divide by Zero"),
    INVALID_DOMAIN("Math Error"),
    OVERFLOW("Overflow"),
    UNDERFLOW("Underflow"),
    INVALID_SYNTAX("Syntax Error"),
    INVALID_FACTORIAL("Invalid Factorial"),
    INVALID_LOGARITHM("Invalid Logarithm"),
    INVALID_ROOT("Invalid Root"),
    INVALID_TRIG_INPUT("Invalid Input");

    private final String displayMessage;

    CalculatorError(String displayMessage) {
        this.displayMessage = displayMessage;
    }

    public String getDisplayMessage() {
        return displayMessage;
    }

    public boolean isError() {
        return this != NONE;
    }
}
