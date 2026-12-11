package com.timelogger.calculator;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Pure, Swing-independent numerical evaluation engine for the GATE Scientific Calculator.
 * Uses {@link BigDecimal} ({@link MathContext#DECIMAL128}) for exact decimal arithmetic
 * and numerically stable algorithms with explicit domain checks for transcendental functions.
 */
public final class CalculatorEngine {
    public static final MathContext MC = MathContext.DECIMAL128;
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal DEG_90 = BigDecimal.valueOf(90);
    private static final BigDecimal DEG_180 = BigDecimal.valueOf(180);
    private static final BigDecimal DEG_360 = BigDecimal.valueOf(360);
    private static final int MAX_FACTORIAL_N = 170;

    private CalculatorEngine() {}

    public static BigDecimal evaluateBinary(CalculatorOperation op, BigDecimal left, BigDecimal right) {
        if (left == null || right == null) {
            throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Missing operand");
        }
        switch (op) {
            case ADD:
                return checkRange(left.add(right, MC));
            case SUBTRACT:
                return checkRange(left.subtract(right, MC));
            case MULTIPLY:
                return checkMultiplyRange(left, right);
            case DIVIDE:
                if (right.compareTo(BigDecimal.ZERO) == 0) {
                    throw new CalculatorException(CalculatorError.DIVIDE_BY_ZERO, "Division by zero");
                }
                return checkDivideRange(left, right);
            case MOD:
                if (right.compareTo(BigDecimal.ZERO) == 0) {
                    throw new CalculatorException(CalculatorError.DIVIDE_BY_ZERO, "Modulus by zero");
                }
                return checkRange(left.remainder(right, MC));
            case PERCENT:
                return checkRange(left.multiply(right, MC).divide(ONE_HUNDRED, MC));
            case POWER:
                return power(left, right);
            case YROOT:
                return yroot(left, right);
            case LOG_BASE:
                return logBase(left, right);
            default:
                throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Not a binary operation: " + op);
        }
    }

    public static BigDecimal evaluateUnary(CalculatorOperation op, BigDecimal operand, boolean useDegrees) {
        if (operand == null) {
            throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Missing operand");
        }
        double x = operand.doubleValue();
        switch (op) {
            case SIN:
                return sin(operand, useDegrees);
            case COS:
                return cos(operand, useDegrees);
            case TAN:
                return tan(operand, useDegrees);
            case ASIN: {
                if (operand.abs().compareTo(BigDecimal.ONE) > 0) {
                    throw new CalculatorException(CalculatorError.INVALID_TRIG_INPUT, "asin domain is [-1, 1]");
                }
                double rad = Math.asin(x);
                return CalculatorFormatter.fromTranscendentalDouble(useDegrees ? Math.toDegrees(rad) : rad);
            }
            case ACOS: {
                if (operand.abs().compareTo(BigDecimal.ONE) > 0) {
                    throw new CalculatorException(CalculatorError.INVALID_TRIG_INPUT, "acos domain is [-1, 1]");
                }
                double rad = Math.acos(x);
                return CalculatorFormatter.fromTranscendentalDouble(useDegrees ? Math.toDegrees(rad) : rad);
            }
            case ATAN: {
                double rad = Math.atan(x);
                return CalculatorFormatter.fromTranscendentalDouble(useDegrees ? Math.toDegrees(rad) : rad);
            }
            case SINH:
                return checkTranscendental(Math.sinh(x), operand.compareTo(BigDecimal.ZERO) != 0);
            case COSH:
                return checkTranscendental(Math.cosh(x), true);
            case TANH:
                return CalculatorFormatter.fromTranscendentalDouble(Math.tanh(x));
            case ASINH: {
                // Odd symmetry avoids catastrophic cancellation for negative x
                double absX = Math.abs(x);
                double res = Math.log(absX + Math.hypot(absX, 1.0));
                if (x < 0) res = -res;
                return CalculatorFormatter.fromTranscendentalDouble(res);
            }
            case ACOSH: {
                if (operand.compareTo(BigDecimal.ONE) < 0) {
                    throw new CalculatorException(CalculatorError.INVALID_DOMAIN, "acosh domain is [1, +inf)");
                }
                double res = Math.log(x + Math.sqrt((x - 1.0) * (x + 1.0)));
                return CalculatorFormatter.fromTranscendentalDouble(res);
            }
            case ATANH: {
                if (operand.abs().compareTo(BigDecimal.ONE) >= 0) {
                    throw new CalculatorException(CalculatorError.INVALID_DOMAIN, "atanh domain is (-1, 1)");
                }
                double res = 0.5 * (Math.log1p(x) - Math.log1p(-x));
                return CalculatorFormatter.fromTranscendentalDouble(res);
            }
            case LN:
                if (operand.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new CalculatorException(CalculatorError.INVALID_LOGARITHM, "ln domain is (0, +inf)");
                }
                return CalculatorFormatter.fromTranscendentalDouble(Math.log(x));
            case LOG10:
                if (operand.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new CalculatorException(CalculatorError.INVALID_LOGARITHM, "log10 domain is (0, +inf)");
                }
                return CalculatorFormatter.fromTranscendentalDouble(Math.log10(x));
            case LOG2:
                if (operand.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new CalculatorException(CalculatorError.INVALID_LOGARITHM, "log2 domain is (0, +inf)");
                }
                return CalculatorFormatter.fromTranscendentalDouble(Math.log(x) / Math.log(2.0));
            case SQRT:
                if (operand.compareTo(BigDecimal.ZERO) < 0) {
                    throw new CalculatorException(CalculatorError.INVALID_DOMAIN, "sqrt domain is [0, +inf)");
                }
                return checkRange(operand.sqrt(MC));
            case CBRT:
                return CalculatorFormatter.fromTranscendentalDouble(Math.cbrt(x));
            case FACTORIAL:
                return factorial(operand);
            case RECIPROCAL:
                if (operand.compareTo(BigDecimal.ZERO) == 0) {
                    throw new CalculatorException(CalculatorError.DIVIDE_BY_ZERO, "Reciprocal of zero");
                }
                return checkDivideRange(BigDecimal.ONE, operand);
            case SQUARE:
                return checkMultiplyRange(operand, operand);
            case CUBE: {
                BigDecimal sq = checkMultiplyRange(operand, operand);
                return checkMultiplyRange(sq, operand);
            }
            case EXP_E:
                return checkTranscendental(Math.exp(x), true);
            case POW10:
                return power(BigDecimal.TEN, operand);
            case ABS:
                return operand.abs();
            default:
                throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Not a unary operation: " + op);
        }
    }

    public static BigDecimal factorial(BigDecimal operand) {
        if (operand.compareTo(BigDecimal.ZERO) < 0) {
            throw new CalculatorException(CalculatorError.INVALID_FACTORIAL, "Factorial of negative number");
        }
        BigDecimal stripped = operand.stripTrailingZeros();
        if (stripped.scale() > 0) {
            throw new CalculatorException(CalculatorError.INVALID_FACTORIAL, "Factorial requires an integer");
        }
        BigInteger nBig;
        try {
            nBig = stripped.toBigIntegerExact();
        } catch (ArithmeticException ex) {
            throw new CalculatorException(CalculatorError.INVALID_FACTORIAL, "Factorial requires an integer");
        }
        if (nBig.compareTo(BigInteger.valueOf(MAX_FACTORIAL_N)) > 0) {
            throw new CalculatorException(CalculatorError.OVERFLOW, "Factorial input exceeds 170");
        }
        int n = nBig.intValue();
        BigDecimal res = BigDecimal.ONE;
        for (int i = 2; i <= n; i++) {
            res = res.multiply(BigDecimal.valueOf(i));
        }
        return checkRange(res);
    }

    public static BigDecimal power(BigDecimal base, BigDecimal exponent) {
        if (exponent.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ONE;
        }
        if (base.compareTo(BigDecimal.ZERO) == 0) {
            if (exponent.compareTo(BigDecimal.ZERO) < 0) {
                throw new CalculatorException(CalculatorError.DIVIDE_BY_ZERO, "Zero raised to negative power");
            }
            return BigDecimal.ZERO;
        }

        // Use exact BigDecimal power for reasonable integer exponents
        BigDecimal strippedExp = exponent.stripTrailingZeros();
        if (strippedExp.scale() <= 0) {
            try {
                int expInt = strippedExp.intValueExact();
                if (Math.abs(expInt) <= 1000) {
                    if (expInt > 0) {
                        return checkRange(base.pow(expInt, MC));
                    } else {
                        BigDecimal posPow = base.pow(-expInt, MC);
                        if (posPow.compareTo(BigDecimal.ZERO) == 0) {
                            throw new CalculatorException(CalculatorError.OVERFLOW, "Power overflow");
                        }
                        return checkDivideRange(BigDecimal.ONE, posPow);
                    }
                }
            } catch (ArithmeticException ignored) {
                // Fall through to double evaluation if exponent doesn't fit in int or overflows
            }
        }

        if (base.compareTo(BigDecimal.ZERO) < 0) {
            throw new CalculatorException(CalculatorError.INVALID_DOMAIN, "Negative base with non-integer exponent");
        }

        double b = base.doubleValue();
        double e = exponent.doubleValue();
        double res = Math.pow(b, e);
        return checkTranscendental(res, true);
    }

    public static BigDecimal yroot(BigDecimal radicand, BigDecimal degree) {
        if (degree.compareTo(BigDecimal.ZERO) == 0) {
            throw new CalculatorException(CalculatorError.INVALID_ROOT, "Zero-degree root is undefined");
        }
        if (radicand.compareTo(BigDecimal.ZERO) == 0) {
            if (degree.compareTo(BigDecimal.ZERO) < 0) {
                throw new CalculatorException(CalculatorError.DIVIDE_BY_ZERO, "Negative root of zero");
            }
            return BigDecimal.ZERO;
        }
        if (radicand.compareTo(BigDecimal.ZERO) < 0) {
            BigDecimal stripped = degree.stripTrailingZeros();
            if (stripped.scale() > 0) {
                throw new CalculatorException(CalculatorError.INVALID_ROOT, "Fractional root of negative number");
            }
            BigInteger degInt = stripped.toBigIntegerExact();
            if (!degInt.mod(BigInteger.TWO).abs().equals(BigInteger.ONE)) {
                throw new CalculatorException(CalculatorError.INVALID_ROOT, "Even root of negative number");
            }
            double mag = Math.pow(-radicand.doubleValue(), 1.0 / degree.doubleValue());
            return checkTranscendental(-mag, true);
        }

        // Exact integer root check via pow? Fall back to 1/degree with transcendental cleanup
        double res = Math.pow(radicand.doubleValue(), 1.0 / degree.doubleValue());
        return checkTranscendental(res, true);
    }

    public static BigDecimal logBase(BigDecimal value, BigDecimal base) {
        if (value.compareTo(BigDecimal.ZERO) <= 0
                || base.compareTo(BigDecimal.ZERO) <= 0
                || base.compareTo(BigDecimal.ONE) == 0) {
            throw new CalculatorException(CalculatorError.INVALID_LOGARITHM, "Invalid logarithm argument or base");
        }
        double res = Math.log(value.doubleValue()) / Math.log(base.doubleValue());
        return CalculatorFormatter.fromTranscendentalDouble(res);
    }

    private static BigDecimal sin(BigDecimal operand, boolean useDegrees) {
        if (useDegrees) {
            BigDecimal norm = normalizeDegrees(operand);
            if (norm.compareTo(BigDecimal.ZERO) == 0 || norm.compareTo(DEG_180) == 0) {
                return BigDecimal.ZERO;
            }
            if (norm.compareTo(DEG_90) == 0) {
                return BigDecimal.ONE;
            }
            if (norm.compareTo(BigDecimal.valueOf(270)) == 0) {
                return BigDecimal.valueOf(-1);
            }
            if (norm.compareTo(BigDecimal.valueOf(30)) == 0 || norm.compareTo(BigDecimal.valueOf(150)) == 0) {
                return new BigDecimal("0.5");
            }
            if (norm.compareTo(BigDecimal.valueOf(210)) == 0 || norm.compareTo(BigDecimal.valueOf(330)) == 0) {
                return new BigDecimal("-0.5");
            }
            return CalculatorFormatter.fromTranscendentalDouble(Math.sin(Math.toRadians(norm.doubleValue())));
        }
        double val = Math.sin(operand.doubleValue());
        if (Math.abs(val) < 1e-15) {
            // Handle sin(pi) / sin(2*pi) floating-point residual when operand is near k*pi
            double k = operand.doubleValue() / Math.PI;
            if (Math.abs(k - Math.rint(k)) < 1e-14 && operand.compareTo(BigDecimal.ZERO) != 0) {
                return BigDecimal.ZERO;
            }
        }
        return CalculatorFormatter.fromTranscendentalDouble(val);
    }

    private static BigDecimal cos(BigDecimal operand, boolean useDegrees) {
        if (useDegrees) {
            BigDecimal norm = normalizeDegrees(operand);
            if (norm.compareTo(DEG_90) == 0 || norm.compareTo(BigDecimal.valueOf(270)) == 0) {
                return BigDecimal.ZERO;
            }
            if (norm.compareTo(BigDecimal.ZERO) == 0) {
                return BigDecimal.ONE;
            }
            if (norm.compareTo(DEG_180) == 0) {
                return BigDecimal.valueOf(-1);
            }
            if (norm.compareTo(BigDecimal.valueOf(60)) == 0 || norm.compareTo(BigDecimal.valueOf(300)) == 0) {
                return new BigDecimal("0.5");
            }
            if (norm.compareTo(BigDecimal.valueOf(120)) == 0 || norm.compareTo(BigDecimal.valueOf(240)) == 0) {
                return new BigDecimal("-0.5");
            }
            return CalculatorFormatter.fromTranscendentalDouble(Math.cos(Math.toRadians(norm.doubleValue())));
        }
        double val = Math.cos(operand.doubleValue());
        if (Math.abs(val) < 1e-15) {
            double k = (operand.doubleValue() / Math.PI) - 0.5;
            if (Math.abs(k - Math.rint(k)) < 1e-14) {
                return BigDecimal.ZERO;
            }
        }
        return CalculatorFormatter.fromTranscendentalDouble(val);
    }

    private static BigDecimal tan(BigDecimal operand, boolean useDegrees) {
        if (useDegrees) {
            BigDecimal norm = normalizeDegrees(operand);
            if (norm.compareTo(DEG_90) == 0 || norm.compareTo(BigDecimal.valueOf(270)) == 0) {
                throw new CalculatorException(CalculatorError.INVALID_TRIG_INPUT, "tan is undefined at 90° + 180°k");
            }
            if (norm.compareTo(BigDecimal.ZERO) == 0 || norm.compareTo(DEG_180) == 0) {
                return BigDecimal.ZERO;
            }
            if (norm.compareTo(BigDecimal.valueOf(45)) == 0 || norm.compareTo(BigDecimal.valueOf(225)) == 0) {
                return BigDecimal.ONE;
            }
            if (norm.compareTo(BigDecimal.valueOf(135)) == 0 || norm.compareTo(BigDecimal.valueOf(315)) == 0) {
                return BigDecimal.valueOf(-1);
            }
            return CalculatorFormatter.fromTranscendentalDouble(Math.tan(Math.toRadians(norm.doubleValue())));
        }
        double val = Math.tan(operand.doubleValue());
        if (Math.abs(val) > 1e15 || Double.isInfinite(val)) {
            throw new CalculatorException(CalculatorError.INVALID_TRIG_INPUT, "tan is undefined");
        }
        return CalculatorFormatter.fromTranscendentalDouble(val);
    }

    private static BigDecimal normalizeDegrees(BigDecimal deg) {
        BigDecimal rem = deg.remainder(DEG_360, MC);
        if (rem.compareTo(BigDecimal.ZERO) < 0) {
            rem = rem.add(DEG_360, MC);
        }
        return rem.stripTrailingZeros();
    }

    private static BigDecimal checkTranscendental(double val, boolean nonZeroExpected) {
        if (Double.isNaN(val)) {
            throw new CalculatorException(CalculatorError.INVALID_DOMAIN, "Result is undefined");
        }
        if (Double.isInfinite(val)) {
            throw new CalculatorException(CalculatorError.OVERFLOW, "Result overflowed");
        }
        if (nonZeroExpected && val == 0.0) {
            throw new CalculatorException(CalculatorError.UNDERFLOW, "Result underflowed");
        }
        BigDecimal bd = CalculatorFormatter.fromTranscendentalDouble(val);
        return checkRange(bd);
    }

    private static BigDecimal checkMultiplyRange(BigDecimal a, BigDecimal b) {
        BigDecimal res = a.multiply(b, MC);
        if (a.compareTo(BigDecimal.ZERO) != 0 && b.compareTo(BigDecimal.ZERO) != 0) {
            if (res.compareTo(BigDecimal.ZERO) == 0 || res.abs().compareTo(CalculatorFormatter.MIN_POSITIVE_SUPPORTED) < 0) {
                throw new CalculatorException(CalculatorError.UNDERFLOW, "Multiplication underflow");
            }
        }
        return checkRange(res);
    }

    private static BigDecimal checkDivideRange(BigDecimal a, BigDecimal b) {
        BigDecimal res = a.divide(b, MC);
        if (a.compareTo(BigDecimal.ZERO) != 0) {
            if (res.compareTo(BigDecimal.ZERO) == 0 || res.abs().compareTo(CalculatorFormatter.MIN_POSITIVE_SUPPORTED) < 0) {
                throw new CalculatorException(CalculatorError.UNDERFLOW, "Division underflow");
            }
        }
        return checkRange(res);
    }

    public static BigDecimal checkRange(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal abs = value.abs();
        if (abs.compareTo(CalculatorFormatter.MAX_SUPPORTED) > 0) {
            throw new CalculatorException(CalculatorError.OVERFLOW, "Overflow");
        }
        if (abs.compareTo(CalculatorFormatter.MIN_POSITIVE_SUPPORTED) < 0) {
            throw new CalculatorException(CalculatorError.UNDERFLOW, "Underflow");
        }
        return value;
    }
}
