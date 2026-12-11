package com.timelogger.calculator;

/**
 * Checked/unchecked exception carrying a typed {@link CalculatorError}.
 */
public class CalculatorException extends RuntimeException {
    private final CalculatorError error;

    public CalculatorException(CalculatorError error, String message) {
        super(message);
        this.error = error;
    }

    public CalculatorError getError() {
        return error;
    }
}
