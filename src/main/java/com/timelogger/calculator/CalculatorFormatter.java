package com.timelogger.calculator;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Formats internal {@link BigDecimal} values for the calculator display
 * without exposing IEEE-754 Infinity, NaN, or -0 artifacts.
 */
public final class CalculatorFormatter {
    public static final BigDecimal MAX_SUPPORTED = new BigDecimal("1e308");
    public static final BigDecimal MIN_POSITIVE_SUPPORTED = new BigDecimal("1e-323");
    private static final BigDecimal SCI_UPPER_THRESHOLD = new BigDecimal("1e16");
    private static final BigDecimal SCI_LOWER_THRESHOLD = new BigDecimal("1e-12");

    private CalculatorFormatter() {}

    public static String format(BigDecimal value) {
        if (value == null) {
            return "0";
        }
        if (value.compareTo(BigDecimal.ZERO) == 0) {
            return "0";
        }

        BigDecimal abs = value.abs();
        if (abs.compareTo(MAX_SUPPORTED) > 0) {
            throw new CalculatorException(CalculatorError.OVERFLOW, "Result exceeds maximum supported range (10^308)");
        }
        if (abs.compareTo(MIN_POSITIVE_SUPPORTED) < 0) {
            throw new CalculatorException(CalculatorError.UNDERFLOW, "Result below minimum supported range (10^-323)");
        }

        if (abs.compareTo(SCI_UPPER_THRESHOLD) >= 0 || abs.compareTo(SCI_LOWER_THRESHOLD) < 0) {
            DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
            DecimalFormat sci = new DecimalFormat("0.##############E0", symbols);
            String formatted = sci.format(value);
            // Normalize E notation to match lowercase e+ / e- style where positive
            int eIdx = formatted.indexOf('E');
            if (eIdx != -1) {
                String mantissa = formatted.substring(0, eIdx);
                String expPart = formatted.substring(eIdx + 1);
                if (!expPart.startsWith("-")) {
                    expPart = "+" + expPart;
                }
                return mantissa + "e" + expPart;
            }
            return formatted;
        }

        BigDecimal rounded = value.setScale(14, RoundingMode.HALF_UP).stripTrailingZeros();
        if (rounded.compareTo(BigDecimal.ZERO) == 0) {
            return "0";
        }
        if (rounded.scale() <= 0) {
            return rounded.toPlainString();
        }
        return rounded.toPlainString();
    }

    /**
     * Converts a finite double from transcendental math into a clean BigDecimal,
     * rounding away 15th/16th-digit IEEE-754 representation noise.
     */
    public static BigDecimal fromTranscendentalDouble(double d) {
        if (Double.isNaN(d)) {
            throw new CalculatorException(CalculatorError.INVALID_DOMAIN, "Result is undefined");
        }
        if (Double.isInfinite(d)) {
            throw new CalculatorException(CalculatorError.OVERFLOW, "Result overflowed double precision");
        }
        if (d == 0.0) {
            return BigDecimal.ZERO;
        }
        BigDecimal bd = new BigDecimal(d, new MathContext(14, RoundingMode.HALF_UP)).stripTrailingZeros();
        if (bd.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return bd;
    }
}
