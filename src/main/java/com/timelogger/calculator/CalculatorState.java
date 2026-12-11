package com.timelogger.calculator;

import com.timelogger.calculator.CalculatorParser.ExprToken;
import com.timelogger.calculator.CalculatorParser.OperatorToken;
import com.timelogger.calculator.CalculatorParser.ParenToken;
import com.timelogger.calculator.CalculatorParser.ValueToken;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic state machine for the GATE Scientific Calculator.
 * Completely independent of Swing UI components; the UI is a pure projection of this state.
 */
public class CalculatorState {
    public enum EntryMode {
        INITIAL,
        ENTERING_MANTISSA,
        ENTERING_EXPONENT,
        RESULT_DISPLAYED,
        ERROR
    }

    public enum AngleMode {
        DEG,
        RAD
    }

    private EntryMode entryMode = EntryMode.INITIAL;
    private AngleMode angleMode = AngleMode.DEG;
    private CalculatorError error = CalculatorError.NONE;

    private StringBuilder mantissaBuffer = new StringBuilder("0");
    private boolean expNegative = false;
    private StringBuilder expDigitsBuffer = new StringBuilder();

    private final List<ExprToken> tokens = new ArrayList<>();
    private int openParenCount = 0;

    private String lowerDisplay = "0";
    private String upperDisplay = "";
    private BigDecimal lastResult = BigDecimal.ZERO;
    private boolean justEvaluated = false;

    private BigDecimal memoryValue = BigDecimal.ZERO;
    private boolean hasMemory = false;

    public EntryMode getEntryMode() {
        return entryMode;
    }

    public AngleMode getAngleMode() {
        return angleMode;
    }

    public CalculatorError getError() {
        return error;
    }

    public boolean isError() {
        return error != CalculatorError.NONE;
    }

    public String getLowerDisplay() {
        return lowerDisplay;
    }

    public String getUpperDisplay() {
        return upperDisplay;
    }

    public BigDecimal getMemoryValue() {
        return memoryValue;
    }

    public boolean hasMemory() {
        return hasMemory;
    }

    public BigDecimal getLastResult() {
        return lastResult;
    }

    public int getOpenParenCount() {
        return openParenCount;
    }

    public synchronized void press(CalculatorKey key) {
        if (key == null) return;

        // Angle mode switches are allowed anytime unless in error? Allow anytime except error
        if (key == CalculatorKey.CLEAR) {
            clearAll();
            return;
        }
        if (key == CalculatorKey.MODE_DEG) {
            angleMode = AngleMode.DEG;
            return;
        }
        if (key == CalculatorKey.MODE_RAD) {
            angleMode = AngleMode.RAD;
            return;
        }

        // In ERROR state, only CLEAR (handled above) is accepted (matches GATE rule)
        if (entryMode == EntryMode.ERROR) {
            return;
        }

        try {
            switch (key) {
                case DIGIT_0, DIGIT_1, DIGIT_2, DIGIT_3, DIGIT_4,
                     DIGIT_5, DIGIT_6, DIGIT_7, DIGIT_8, DIGIT_9 -> handleDigit(key.ordinal() - CalculatorKey.DIGIT_0.ordinal());
                case DECIMAL -> handleDecimal();
                case BACKSPACE -> handleBackspace();
                case NEGATE -> handleNegate();
                case EXP_SCI -> handleExpSci();
                case PI -> handleConstant(new BigDecimal(Math.PI, CalculatorEngine.MC), "π");
                case E -> handleConstant(new BigDecimal(Math.E, CalculatorEngine.MC), "e");
                case OPEN_PAREN -> handleOpenParen();
                case CLOSE_PAREN -> handleCloseParen();
                case ADD -> handleBinaryOp(CalculatorOperation.ADD);
                case SUBTRACT -> handleBinaryOp(CalculatorOperation.SUBTRACT);
                case MULTIPLY -> handleBinaryOp(CalculatorOperation.MULTIPLY);
                case DIVIDE -> handleBinaryOp(CalculatorOperation.DIVIDE);
                case MOD -> handleBinaryOp(CalculatorOperation.MOD);
                case PERCENT -> handleBinaryOp(CalculatorOperation.PERCENT);
                case POWER -> handleBinaryOp(CalculatorOperation.POWER);
                case YROOT -> handleBinaryOp(CalculatorOperation.YROOT);
                case LOG_BASE -> handleBinaryOp(CalculatorOperation.LOG_BASE);
                case SIN -> handleUnaryOp(CalculatorOperation.SIN);
                case COS -> handleUnaryOp(CalculatorOperation.COS);
                case TAN -> handleUnaryOp(CalculatorOperation.TAN);
                case ASIN -> handleUnaryOp(CalculatorOperation.ASIN);
                case ACOS -> handleUnaryOp(CalculatorOperation.ACOS);
                case ATAN -> handleUnaryOp(CalculatorOperation.ATAN);
                case SINH -> handleUnaryOp(CalculatorOperation.SINH);
                case COSH -> handleUnaryOp(CalculatorOperation.COSH);
                case TANH -> handleUnaryOp(CalculatorOperation.TANH);
                case ASINH -> handleUnaryOp(CalculatorOperation.ASINH);
                case ACOSH -> handleUnaryOp(CalculatorOperation.ACOSH);
                case ATANH -> handleUnaryOp(CalculatorOperation.ATANH);
                case LN -> handleUnaryOp(CalculatorOperation.LN);
                case LOG10 -> handleUnaryOp(CalculatorOperation.LOG10);
                case LOG2 -> handleUnaryOp(CalculatorOperation.LOG2);
                case SQRT -> handleUnaryOp(CalculatorOperation.SQRT);
                case CBRT -> handleUnaryOp(CalculatorOperation.CBRT);
                case FACTORIAL -> handleUnaryOp(CalculatorOperation.FACTORIAL);
                case RECIPROCAL -> handleUnaryOp(CalculatorOperation.RECIPROCAL);
                case SQUARE -> handleUnaryOp(CalculatorOperation.SQUARE);
                case CUBE -> handleUnaryOp(CalculatorOperation.CUBE);
                case EXP_E -> handleUnaryOp(CalculatorOperation.EXP_E);
                case POW10 -> handleUnaryOp(CalculatorOperation.POW10);
                case ABS -> handleUnaryOp(CalculatorOperation.ABS);
                case EQUALS -> handleEquals();
                case MC -> {
                    memoryValue = BigDecimal.ZERO;
                    hasMemory = false;
                }
                case MR -> handleMemoryRecall();
                case MS -> {
                    BigDecimal val = getCurrentValue();
                    memoryValue = val;
                    hasMemory = true;
                    lastResult = val;
                    entryMode = EntryMode.RESULT_DISPLAYED;
                    justEvaluated = true;
                }
                case M_PLUS -> {
                    BigDecimal val = getCurrentValue();
                    memoryValue = CalculatorEngine.checkRange(memoryValue.add(val, CalculatorEngine.MC));
                    hasMemory = true;
                    lastResult = val;
                    entryMode = EntryMode.RESULT_DISPLAYED;
                    justEvaluated = true;
                }
                case M_MINUS -> {
                    BigDecimal val = getCurrentValue();
                    memoryValue = CalculatorEngine.checkRange(memoryValue.subtract(val, CalculatorEngine.MC));
                    hasMemory = true;
                    lastResult = val;
                    entryMode = EntryMode.RESULT_DISPLAYED;
                    justEvaluated = true;
                }
                default -> {}
            }
        } catch (CalculatorException cex) {
            enterErrorState(cex.getError());
        } catch (Exception ex) {
            enterErrorState(CalculatorError.INVALID_SYNTAX);
        }
    }

    private void clearAll() {
        entryMode = EntryMode.INITIAL;
        error = CalculatorError.NONE;
        mantissaBuffer = new StringBuilder("0");
        expNegative = false;
        expDigitsBuffer = new StringBuilder();
        tokens.clear();
        openParenCount = 0;
        lowerDisplay = "0";
        upperDisplay = "";
        lastResult = BigDecimal.ZERO;
        justEvaluated = false;
    }

    private void enterErrorState(CalculatorError err) {
        this.error = err;
        this.entryMode = EntryMode.ERROR;
        this.lowerDisplay = err.getDisplayMessage();
    }

    private void handleDigit(int digit) {
        if (entryMode == EntryMode.RESULT_DISPLAYED) {
            // Starting a fresh calculation after equals
            if (justEvaluated || tokens.isEmpty() || !(tokens.get(tokens.size() - 1) instanceof OperatorToken)) {
                tokens.clear();
                openParenCount = 0;
                upperDisplay = "";
            }
            justEvaluated = false;
            mantissaBuffer = new StringBuilder(String.valueOf(digit));
            expNegative = false;
            expDigitsBuffer.setLength(0);
            entryMode = EntryMode.ENTERING_MANTISSA;
            lowerDisplay = mantissaBuffer.toString();
            return;
        }

        if (entryMode == EntryMode.ENTERING_EXPONENT) {
            if (expDigitsBuffer.length() < 3) {
                if (expDigitsBuffer.length() == 1 && expDigitsBuffer.charAt(0) == '0') {
                    expDigitsBuffer.setCharAt(0, (char) ('0' + digit));
                } else {
                    expDigitsBuffer.append(digit);
                }
            }
            updateExponentDisplay();
            return;
        }

        // INITIAL or ENTERING_MANTISSA
        if (entryMode == EntryMode.INITIAL) {
            mantissaBuffer = new StringBuilder(String.valueOf(digit));
            entryMode = EntryMode.ENTERING_MANTISSA;
        } else {
            if (mantissaBuffer.toString().equals("0")) {
                mantissaBuffer.setCharAt(0, (char) ('0' + digit));
            } else if (mantissaBuffer.toString().equals("-0")) {
                mantissaBuffer.setCharAt(1, (char) ('0' + digit));
            } else if (mantissaBuffer.length() < 24) {
                mantissaBuffer.append(digit);
            }
        }
        lowerDisplay = mantissaBuffer.toString();
    }

    private void handleDecimal() {
        if (entryMode == EntryMode.ENTERING_EXPONENT) {
            // Exponents in scientific notation are integers
            return;
        }
        if (entryMode == EntryMode.RESULT_DISPLAYED) {
            if (justEvaluated || tokens.isEmpty() || !(tokens.get(tokens.size() - 1) instanceof OperatorToken)) {
                tokens.clear();
                openParenCount = 0;
                upperDisplay = "";
            }
            justEvaluated = false;
            mantissaBuffer = new StringBuilder("0.");
            entryMode = EntryMode.ENTERING_MANTISSA;
            lowerDisplay = mantissaBuffer.toString();
            return;
        }
        if (entryMode == EntryMode.INITIAL) {
            mantissaBuffer = new StringBuilder("0.");
            entryMode = EntryMode.ENTERING_MANTISSA;
        } else if (mantissaBuffer.indexOf(".") == -1) {
            mantissaBuffer.append('.');
        }
        lowerDisplay = mantissaBuffer.toString();
    }

    private void handleBackspace() {
        if (entryMode == EntryMode.ENTERING_EXPONENT) {
            if (expDigitsBuffer.length() > 0) {
                expDigitsBuffer.deleteCharAt(expDigitsBuffer.length() - 1);
                updateExponentDisplay();
            } else {
                // Exit exponent entry back to mantissa
                expNegative = false;
                entryMode = EntryMode.ENTERING_MANTISSA;
                lowerDisplay = mantissaBuffer.toString();
            }
            return;
        }
        if (entryMode == EntryMode.ENTERING_MANTISSA) {
            if (mantissaBuffer.length() > 0) {
                mantissaBuffer.deleteCharAt(mantissaBuffer.length() - 1);
            }
            if (mantissaBuffer.length() == 0 || mantissaBuffer.toString().equals("-")) {
                mantissaBuffer = new StringBuilder("0");
                entryMode = EntryMode.INITIAL;
            }
            lowerDisplay = mantissaBuffer.toString();
        }
    }

    private void handleNegate() {
        if (entryMode == EntryMode.ENTERING_EXPONENT) {
            expNegative = !expNegative;
            updateExponentDisplay();
            return;
        }
        if (entryMode == EntryMode.RESULT_DISPLAYED) {
            // Negate current result
            if (lastResult.compareTo(BigDecimal.ZERO) != 0) {
                lastResult = lastResult.negate();
                String formatted = CalculatorFormatter.format(lastResult);
                mantissaBuffer = new StringBuilder(formatted);
                lowerDisplay = formatted;
                if (justEvaluated) {
                    tokens.clear();
                    openParenCount = 0;
                    tokens.add(new ValueToken(lastResult, formatted));
                    upperDisplay = formatted;
                    justEvaluated = false;
                } else if (!tokens.isEmpty() && tokens.get(tokens.size() - 1) instanceof ValueToken) {
                    tokens.set(tokens.size() - 1, new ValueToken(lastResult, formatted));
                    upperDisplay = CalculatorParser.formatHistory(tokens);
                }
            }
            return;
        }
        if (mantissaBuffer.toString().equals("0")) {
            return;
        }
        if (mantissaBuffer.charAt(0) == '-') {
            mantissaBuffer.deleteCharAt(0);
        } else {
            mantissaBuffer.insert(0, '-');
        }
        lowerDisplay = mantissaBuffer.toString();
    }

    private void handleExpSci() {
        if (entryMode == EntryMode.ENTERING_EXPONENT) {
            return;
        }
        if (entryMode == EntryMode.RESULT_DISPLAYED) {
            if (justEvaluated || tokens.isEmpty() || !(tokens.get(tokens.size() - 1) instanceof OperatorToken)) {
                tokens.clear();
                openParenCount = 0;
                upperDisplay = "";
            }
            mantissaBuffer = new StringBuilder(CalculatorFormatter.format(lastResult));
        }
        justEvaluated = false;
        expNegative = false;
        expDigitsBuffer.setLength(0);
        entryMode = EntryMode.ENTERING_EXPONENT;
        updateExponentDisplay();
    }

    private void updateExponentDisplay() {
        String sign = expNegative ? "-" : "+";
        String expStr = expDigitsBuffer.length() == 0 ? "0" : expDigitsBuffer.toString();
        lowerDisplay = mantissaBuffer + "e" + sign + expStr;
    }

    private void handleConstant(BigDecimal value, String symbol) {
        if (justEvaluated || (!tokens.isEmpty() && !(tokens.get(tokens.size() - 1) instanceof OperatorToken)
                && !(tokens.get(tokens.size() - 1) instanceof ParenToken p && p.open()))) {
            tokens.clear();
            openParenCount = 0;
        }
        justEvaluated = false;
        lastResult = value;
        String formatted = CalculatorFormatter.format(value);
        mantissaBuffer = new StringBuilder(formatted);
        expNegative = false;
        expDigitsBuffer.setLength(0);
        entryMode = EntryMode.RESULT_DISPLAYED;
        lowerDisplay = formatted;
        // Replace or keep display cleanly
        upperDisplay = CalculatorParser.formatHistory(tokens);
    }

    private void handleMemoryRecall() {
        if (justEvaluated || (!tokens.isEmpty() && !(tokens.get(tokens.size() - 1) instanceof OperatorToken)
                && !(tokens.get(tokens.size() - 1) instanceof ParenToken p && p.open()))) {
            tokens.clear();
            openParenCount = 0;
        }
        justEvaluated = false;
        lastResult = memoryValue;
        String formatted = CalculatorFormatter.format(memoryValue);
        mantissaBuffer = new StringBuilder(formatted);
        expNegative = false;
        expDigitsBuffer.setLength(0);
        entryMode = EntryMode.RESULT_DISPLAYED;
        lowerDisplay = formatted;
        upperDisplay = CalculatorParser.formatHistory(tokens);
    }

    private void handleOpenParen() {
        if (justEvaluated) {
            tokens.clear();
            openParenCount = 0;
            justEvaluated = false;
        } else if (!tokens.isEmpty()) {
            ExprToken last = tokens.get(tokens.size() - 1);
            if (last instanceof ValueToken || (last instanceof ParenToken p && !p.open())) {
                // Starting fresh expression with '('
                tokens.clear();
                openParenCount = 0;
            }
        }
        tokens.add(new ParenToken(true));
        openParenCount++;
        mantissaBuffer = new StringBuilder("0");
        expNegative = false;
        expDigitsBuffer.setLength(0);
        entryMode = EntryMode.INITIAL;
        upperDisplay = CalculatorParser.formatHistory(tokens);
    }

    private void handleCloseParen() {
        if (openParenCount <= 0) {
            throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Unbalanced closing parenthesis");
        }
        if (tokens.isEmpty()) {
            throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "No matching '('");
        }
        ExprToken last = tokens.get(tokens.size() - 1);
        if (last instanceof OperatorToken || (last instanceof ParenToken p && p.open())) {
            // Commit current operand
            BigDecimal val = getCurrentValue();
            tokens.add(new ValueToken(val, formatTokenDisplay(val)));
        }
        tokens.add(new ParenToken(false));
        openParenCount--;
        mantissaBuffer = new StringBuilder("0");
        expNegative = false;
        expDigitsBuffer.setLength(0);
        entryMode = EntryMode.RESULT_DISPLAYED;
        upperDisplay = CalculatorParser.formatHistory(tokens);
    }

    private void handleBinaryOp(CalculatorOperation op) {
        if (justEvaluated) {
            tokens.clear();
            openParenCount = 0;
            tokens.add(new ValueToken(lastResult, CalculatorFormatter.format(lastResult)));
            tokens.add(new OperatorToken(op));
            justEvaluated = false;
        } else if (tokens.isEmpty()) {
            BigDecimal val = getCurrentValue();
            tokens.add(new ValueToken(val, formatTokenDisplay(val)));
            tokens.add(new OperatorToken(op));
        } else {
            ExprToken last = tokens.get(tokens.size() - 1);
            if (last instanceof OperatorToken) {
                if (entryMode == EntryMode.INITIAL || entryMode == EntryMode.RESULT_DISPLAYED) {
                    // Replace operator sequentially if user didn't enter a new number,
                    // EXCEPT if user recalled MR or constant or computed a unary result?
                    // Wait: if user typed 2 + 30 sin +, last token was ValueToken(0.5, "sin(30)"),
                    // whereas if user typed 2 + *, last token is OperatorToken(+) and entryMode is INITIAL/RESULT_DISPLAYED
                    tokens.set(tokens.size() - 1, new OperatorToken(op));
                } else {
                    BigDecimal val = getCurrentValue();
                    tokens.add(new ValueToken(val, formatTokenDisplay(val)));
                    tokens.add(new OperatorToken(op));
                }
            } else if (last instanceof ParenToken p && p.open()) {
                BigDecimal val = getCurrentValue();
                tokens.add(new ValueToken(val, formatTokenDisplay(val)));
                tokens.add(new OperatorToken(op));
            } else {
                // Last token is ValueToken or CloseParen
                if (entryMode == EntryMode.ENTERING_MANTISSA || entryMode == EntryMode.ENTERING_EXPONENT) {
                    // User started typing a new number after a completed result -> start new expr
                    tokens.clear();
                    openParenCount = 0;
                    BigDecimal val = getCurrentValue();
                    tokens.add(new ValueToken(val, formatTokenDisplay(val)));
                    tokens.add(new OperatorToken(op));
                } else {
                    tokens.add(new OperatorToken(op));
                }
            }
        }

        mantissaBuffer = new StringBuilder("0");
        expNegative = false;
        expDigitsBuffer.setLength(0);
        entryMode = EntryMode.INITIAL;
        upperDisplay = CalculatorParser.formatHistory(tokens);
    }

    private void handleUnaryOp(CalculatorOperation op) {
        boolean useDegrees = (angleMode == AngleMode.DEG);

        if (justEvaluated) {
            BigDecimal res = CalculatorEngine.evaluateUnary(op, lastResult, useDegrees);
            String resText = CalculatorFormatter.format(lastResult);
            String newHist = op.getSymbol() + "(" + resText + ")";
            tokens.clear();
            openParenCount = 0;
            tokens.add(new ValueToken(res, newHist));
            lastResult = res;
            String formatted = CalculatorFormatter.format(res);
            mantissaBuffer = new StringBuilder(formatted);
            expNegative = false;
            expDigitsBuffer.setLength(0);
            entryMode = EntryMode.RESULT_DISPLAYED;
            justEvaluated = false;
            lowerDisplay = formatted;
            upperDisplay = CalculatorParser.formatHistory(tokens);
            return;
        }

        if (!tokens.isEmpty() && tokens.get(tokens.size() - 1) instanceof ParenToken p && !p.open()
                && (entryMode == EntryMode.RESULT_DISPLAYED || entryMode == EntryMode.INITIAL)) {
            // Apply unary function to the entire preceding (...) group! e.g. (2 + 3) -> x^2
            int depth = 0;
            int openIdx = -1;
            for (int i = tokens.size() - 1; i >= 0; i--) {
                if (tokens.get(i) instanceof ParenToken pt) {
                    depth += pt.open() ? -1 : 1;
                    if (depth == 0) {
                        openIdx = i;
                        break;
                    }
                }
            }
            if (openIdx == -1) {
                throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Unbalanced parentheses");
            }
            List<ExprToken> subList = new ArrayList<>(tokens.subList(openIdx, tokens.size()));
            BigDecimal groupVal = CalculatorParser.evaluateTokens(subList);
            BigDecimal res = CalculatorEngine.evaluateUnary(op, groupVal, useDegrees);
            String groupHist = CalculatorParser.formatHistory(subList);
            String newHist = op.getSymbol() + "(" + groupHist.substring(1, groupHist.length() - 1) + ")";

            tokens.subList(openIdx, tokens.size()).clear();
            tokens.add(new ValueToken(res, newHist));
            lastResult = res;
            String formatted = CalculatorFormatter.format(res);
            mantissaBuffer = new StringBuilder(formatted);
            expNegative = false;
            expDigitsBuffer.setLength(0);
            entryMode = EntryMode.RESULT_DISPLAYED;
            lowerDisplay = formatted;
            upperDisplay = CalculatorParser.formatHistory(tokens);
            return;
        }

        if (!tokens.isEmpty() && tokens.get(tokens.size() - 1) instanceof ValueToken prevVal
                && entryMode == EntryMode.RESULT_DISPLAYED) {
            // Chained scientific function on previous unary/value token: e.g., 30 -> sin -> x^2
            BigDecimal res = CalculatorEngine.evaluateUnary(op, prevVal.value(), useDegrees);
            String newHist = op.getSymbol() + "(" + prevVal.displayText() + ")";
            tokens.set(tokens.size() - 1, new ValueToken(res, newHist));
            lastResult = res;
            String formatted = CalculatorFormatter.format(res);
            mantissaBuffer = new StringBuilder(formatted);
            expNegative = false;
            expDigitsBuffer.setLength(0);
            entryMode = EntryMode.RESULT_DISPLAYED;
            lowerDisplay = formatted;
            upperDisplay = CalculatorParser.formatHistory(tokens);
            return;
        }

        // Standard postfix unary on current entry (e.g. 2 -> + -> 30 -> sin, or 30 -> sin)
        BigDecimal operand = getCurrentValue();
        String operandText = formatTokenDisplay(operand);
        BigDecimal res = CalculatorEngine.evaluateUnary(op, operand, useDegrees);
        String newHist = op.getSymbol() + "(" + operandText + ")";

        if (!tokens.isEmpty()) {
            ExprToken last = tokens.get(tokens.size() - 1);
            if (last instanceof OperatorToken || (last instanceof ParenToken p && p.open())) {
                tokens.add(new ValueToken(res, newHist));
            } else {
                tokens.clear();
                openParenCount = 0;
                tokens.add(new ValueToken(res, newHist));
            }
        } else {
            tokens.add(new ValueToken(res, newHist));
        }

        lastResult = res;
        String formatted = CalculatorFormatter.format(res);
        mantissaBuffer = new StringBuilder(formatted);
        expNegative = false;
        expDigitsBuffer.setLength(0);
        entryMode = EntryMode.RESULT_DISPLAYED;
        lowerDisplay = formatted;
        upperDisplay = CalculatorParser.formatHistory(tokens);
    }

    private void handleEquals() {
        if (tokens.isEmpty()) {
            BigDecimal val = getCurrentValue();
            lastResult = val;
            String formatted = CalculatorFormatter.format(val);
            mantissaBuffer = new StringBuilder(formatted);
            expNegative = false;
            expDigitsBuffer.setLength(0);
            entryMode = EntryMode.RESULT_DISPLAYED;
            lowerDisplay = formatted;
            upperDisplay = formatted;
            return;
        }

        ExprToken last = tokens.get(tokens.size() - 1);
        if (last instanceof OperatorToken || (last instanceof ParenToken p && p.open())) {
            BigDecimal val = getCurrentValue();
            tokens.add(new ValueToken(val, formatTokenDisplay(val)));
        }

        BigDecimal res = CalculatorParser.evaluateTokens(tokens);
        String exprHistory = CalculatorParser.formatHistory(tokens);

        lastResult = res;
        String formatted = CalculatorFormatter.format(res);
        mantissaBuffer = new StringBuilder(formatted);
        expNegative = false;
        expDigitsBuffer.setLength(0);
        entryMode = EntryMode.RESULT_DISPLAYED;
        justEvaluated = true;
        lowerDisplay = formatted;
        upperDisplay = exprHistory;

        // Keep tokens as the evaluated single ValueToken?
        // Wait: In verified GATE reference: 2 -> + -> 3 -> = -> = keeps Upper: "2+3", Lower: "5"!
        // And if user then presses + -> 4 -> =, it starts from 5 + 4 = 9!
        // So we keep `tokens` intact for repeated `=` idempotency, and if a binary op follows while RESULT_DISPLAYED,
        // wait: if tokens is `[2, +, 3]` and user presses `+`, handleBinaryOp appends `+` -> `[2, +, 3, +]` which evaluates to `5 + ...`!
    }

    private BigDecimal getCurrentValue() {
        if (entryMode == EntryMode.RESULT_DISPLAYED) {
            return lastResult;
        }
        if (entryMode == EntryMode.ENTERING_EXPONENT) {
            String sign = expNegative ? "-" : "";
            String expStr = expDigitsBuffer.length() == 0 ? "0" : expDigitsBuffer.toString();
            String sciStr = mantissaBuffer + "e" + sign + expStr;
            try {
                return CalculatorEngine.checkRange(new BigDecimal(sciStr, CalculatorEngine.MC));
            } catch (NumberFormatException ex) {
                throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Invalid scientific notation: " + sciStr);
            }
        }
        try {
            return CalculatorEngine.checkRange(new BigDecimal(mantissaBuffer.toString(), CalculatorEngine.MC));
        } catch (NumberFormatException ex) {
            throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Invalid number: " + mantissaBuffer);
        }
    }

    private String formatTokenDisplay(BigDecimal val) {
        if (entryMode == EntryMode.ENTERING_EXPONENT) {
            String sign = expNegative ? "-" : "+";
            String expStr = expDigitsBuffer.length() == 0 ? "0" : expDigitsBuffer.toString();
            return mantissaBuffer + "e" + sign + expStr;
        }
        return CalculatorFormatter.format(val);
    }
}
