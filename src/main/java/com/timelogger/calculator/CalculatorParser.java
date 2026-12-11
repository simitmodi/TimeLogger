package com.timelogger.calculator;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Evaluates structured expression tokens using operator precedence, associativity,
 * and explicit parenthesis validation (shunting-yard algorithm).
 */
public final class CalculatorParser {

    public sealed interface ExprToken permits ValueToken, OperatorToken, ParenToken {
        String toHistoryText();
    }

    public record ValueToken(BigDecimal value, String displayText) implements ExprToken {
        @Override
        public String toHistoryText() {
            return displayText;
        }
    }

    public record OperatorToken(CalculatorOperation operation) implements ExprToken {
        @Override
        public String toHistoryText() {
            return operation.getSymbol();
        }
    }

    public record ParenToken(boolean open) implements ExprToken {
        @Override
        public String toHistoryText() {
            return open ? "(" : ")";
        }
    }

    private CalculatorParser() {}

    public static BigDecimal evaluateTokens(List<ExprToken> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Empty expression");
        }

        List<ExprToken> outputQueue = new ArrayList<>();
        Deque<ExprToken> opStack = new ArrayDeque<>();
        boolean expectOperand = true;

        for (ExprToken token : tokens) {
            if (token instanceof ValueToken) {
                if (!expectOperand) {
                    throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Unexpected value without operator");
                }
                outputQueue.add(token);
                expectOperand = false;
            } else if (token instanceof ParenToken p) {
                if (p.open()) {
                    if (!expectOperand) {
                        throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Missing operator before '('");
                    }
                    opStack.push(p);
                    expectOperand = true;
                } else {
                    if (expectOperand) {
                        throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Empty or incomplete parenthesized expression");
                    }
                    boolean foundOpen = false;
                    while (!opStack.isEmpty()) {
                        ExprToken top = opStack.pop();
                        if (top instanceof ParenToken topParen && topParen.open()) {
                            foundOpen = true;
                            break;
                        }
                        outputQueue.add(top);
                    }
                    if (!foundOpen) {
                        throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Unbalanced closing parenthesis");
                    }
                    expectOperand = false;
                }
            } else if (token instanceof OperatorToken opTok) {
                if (expectOperand) {
                    throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Unexpected operator: " + opTok.operation().getSymbol());
                }
                CalculatorOperation o1 = opTok.operation();
                while (!opStack.isEmpty() && opStack.peek() instanceof OperatorToken topOp) {
                    CalculatorOperation o2 = topOp.operation();
                    if ((!o1.isRightAssociative() && o1.getPrecedence() <= o2.getPrecedence())
                            || (o1.isRightAssociative() && o1.getPrecedence() < o2.getPrecedence())) {
                        outputQueue.add(opStack.pop());
                    } else {
                        break;
                    }
                }
                opStack.push(opTok);
                expectOperand = true;
            }
        }

        if (expectOperand) {
            throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Incomplete expression");
        }

        while (!opStack.isEmpty()) {
            ExprToken top = opStack.pop();
            if (top instanceof ParenToken) {
                throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Unbalanced opening parenthesis");
            }
            outputQueue.add(top);
        }

        Deque<BigDecimal> evalStack = new ArrayDeque<>();
        for (ExprToken token : outputQueue) {
            if (token instanceof ValueToken v) {
                evalStack.push(v.value());
            } else if (token instanceof OperatorToken opTok) {
                if (evalStack.size() < 2) {
                    throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Missing operand for " + opTok.operation().getSymbol());
                }
                BigDecimal right = evalStack.pop();
                BigDecimal left = evalStack.pop();
                evalStack.push(CalculatorEngine.evaluateBinary(opTok.operation(), left, right));
            }
        }

        if (evalStack.size() != 1) {
            throw new CalculatorException(CalculatorError.INVALID_SYNTAX, "Malformed expression");
        }
        return evalStack.pop();
    }

    public static String formatHistory(List<ExprToken> tokens) {
        StringBuilder sb = new StringBuilder();
        for (ExprToken t : tokens) {
            sb.append(t.toHistoryText());
        }
        return sb.toString();
    }
}
