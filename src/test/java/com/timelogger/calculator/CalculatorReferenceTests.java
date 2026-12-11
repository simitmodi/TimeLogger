package com.timelogger.calculator;

import com.timelogger.ScientificCalculator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.math.BigDecimal;
import java.util.Random;

import static com.timelogger.calculator.CalculatorKey.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive verification suite for the GATE Scientific Calculator:
 * - Sequence-based reference tests (arithmetic, trig, scientific, GATE-specific, invalid inputs)
 * - Memory & state transition tests
 * - Property-based & randomized fuzz tests
 * - Swing UI button interaction tests
 */
public class CalculatorReferenceTests {

    private CalculatorState runSeq(CalculatorState.AngleMode mode, CalculatorKey... keys) {
        CalculatorState state = new CalculatorState();
        state.press(mode == CalculatorState.AngleMode.RAD ? MODE_RAD : MODE_DEG);
        for (CalculatorKey k : keys) {
            state.press(k);
        }
        return state;
    }

    private void assertDisplay(String expectedDisplay, CalculatorState.AngleMode mode, CalculatorKey... keys) {
        CalculatorState state = runSeq(mode, keys);
        assertFalse(state.isError(), "Expected no error, but got: " + state.getError() + " (" + state.getLowerDisplay() + ")");
        assertEquals(expectedDisplay, state.getLowerDisplay(), "Display mismatch");
    }

    private void assertApprox(double expected, double tol, CalculatorState.AngleMode mode, CalculatorKey... keys) {
        CalculatorState state = runSeq(mode, keys);
        assertFalse(state.isError(), "Expected no error, but got: " + state.getError());
        double actual = Double.parseDouble(state.getLowerDisplay());
        assertEquals(expected, actual, tol, "Numeric mismatch");
    }

    private void assertError(CalculatorError expectedErr, CalculatorState.AngleMode mode, CalculatorKey... keys) {
        CalculatorState state = runSeq(mode, keys);
        assertTrue(state.isError(), "Expected error " + expectedErr + ", but got display: " + state.getLowerDisplay());
        assertEquals(expectedErr, state.getError(), "Error type mismatch");
    }

    // --- 1. Mandatory Arithmetic Tests ---

    @Test
    @DisplayName("Mandatory arithmetic: precedence, decimals, negatives")
    void testMandatoryArithmetic() {
        assertDisplay("5", CalculatorState.AngleMode.DEG, DIGIT_2, ADD, DIGIT_3, EQUALS);
        assertDisplay("14", CalculatorState.AngleMode.DEG, DIGIT_2, ADD, DIGIT_3, MULTIPLY, DIGIT_4, EQUALS);
        assertDisplay("20", CalculatorState.AngleMode.DEG, OPEN_PAREN, DIGIT_2, ADD, DIGIT_3, CLOSE_PAREN, MULTIPLY, DIGIT_4, EQUALS);
        assertDisplay("-3", CalculatorState.AngleMode.DEG, DIGIT_9, SUBTRACT, DIGIT_1, DIGIT_2, EQUALS);
        assertDisplay("2.5", CalculatorState.AngleMode.DEG, DIGIT_1, DIGIT_0, DIVIDE, DIGIT_4, EQUALS);
        assertDisplay("0.3", CalculatorState.AngleMode.DEG, DIGIT_0, DECIMAL, DIGIT_1, ADD, DIGIT_0, DECIMAL, DIGIT_2, EQUALS);
    }

    // --- 2. Mandatory Trigonometry Tests ---

    @Test
    @DisplayName("Mandatory trigonometry: Deg and Rad modes")
    void testMandatoryTrigonometry() {
        assertDisplay("0.5", CalculatorState.AngleMode.DEG, DIGIT_3, DIGIT_0, SIN);
        assertDisplay("0.5", CalculatorState.AngleMode.DEG, DIGIT_6, DIGIT_0, COS);
        assertDisplay("1", CalculatorState.AngleMode.DEG, DIGIT_4, DIGIT_5, TAN);
        assertApprox(30.0, 1e-9, CalculatorState.AngleMode.DEG, DIGIT_0, DECIMAL, DIGIT_5, ASIN);

        assertDisplay("1", CalculatorState.AngleMode.RAD, PI, DIVIDE, DIGIT_2, EQUALS, SIN);
        assertDisplay("-1", CalculatorState.AngleMode.RAD, PI, COS);
    }

    // --- 3. Mandatory Scientific Tests ---

    @Test
    @DisplayName("Mandatory scientific functions: roots, powers, logs, factorials, reciprocals")
    void testMandatoryScientific() {
        assertDisplay("12", CalculatorState.AngleMode.DEG, DIGIT_1, DIGIT_4, DIGIT_4, SQRT);
        assertDisplay("-3", CalculatorState.AngleMode.DEG, DIGIT_2, DIGIT_7, NEGATE, CBRT);
        assertDisplay("8", CalculatorState.AngleMode.DEG, DIGIT_2, POWER, DIGIT_3, EQUALS);
        assertDisplay("0.125", CalculatorState.AngleMode.DEG, DIGIT_2, POWER, DIGIT_3, NEGATE, EQUALS);
        assertDisplay("3", CalculatorState.AngleMode.DEG, DIGIT_1, DIGIT_0, DIGIT_0, DIGIT_0, LOG10);
        assertApprox(1.0, 1e-12, CalculatorState.AngleMode.DEG, E, LN);
        assertDisplay("10", CalculatorState.AngleMode.DEG, DIGIT_1, DIGIT_0, DIGIT_2, DIGIT_4, LOG2);
        assertDisplay("3", CalculatorState.AngleMode.DEG, DIGIT_8, LOG_BASE, DIGIT_2, EQUALS);
        assertDisplay("2", CalculatorState.AngleMode.DEG, DIGIT_8, YROOT, DIGIT_3, EQUALS);
        assertDisplay("1", CalculatorState.AngleMode.DEG, DIGIT_0, EXP_E);
        assertDisplay("0.001", CalculatorState.AngleMode.DEG, DIGIT_3, NEGATE, POW10);
        assertDisplay("120", CalculatorState.AngleMode.DEG, DIGIT_5, FACTORIAL);
        assertDisplay("1", CalculatorState.AngleMode.DEG, DIGIT_0, FACTORIAL);
        assertDisplay("0.125", CalculatorState.AngleMode.DEG, DIGIT_8, RECIPROCAL);
    }

    // --- 4. Mandatory GATE-Specific Tests ---

    @Test
    @DisplayName("Mandatory GATE-specific behaviours: %, mod, Exp, chaining, parentheses, repeated equals")
    void testMandatoryGateSpecific() {
        assertDisplay("20", CalculatorState.AngleMode.DEG, DIGIT_2, DIGIT_0, DIGIT_0, PERCENT, DIGIT_1, DIGIT_0, EQUALS);
        assertDisplay("2", CalculatorState.AngleMode.DEG, DIGIT_1, DIGIT_7, MOD, DIGIT_5, EQUALS);
        assertDisplay("1500", CalculatorState.AngleMode.DEG, DIGIT_1, DECIMAL, DIGIT_5, EXP_SCI, DIGIT_3, EQUALS);
        assertDisplay("0.00025", CalculatorState.AngleMode.DEG, DIGIT_2, DECIMAL, DIGIT_5, EXP_SCI, DIGIT_4, NEGATE, EQUALS);

        // Chained scientific operations
        assertDisplay("16", CalculatorState.AngleMode.DEG, DIGIT_1, DIGIT_6, SQRT, SQUARE);
        assertDisplay("2", CalculatorState.AngleMode.DEG, DIGIT_3, DIGIT_0, SIN, RECIPROCAL);
        assertDisplay("2.5", CalculatorState.AngleMode.DEG, DIGIT_2, ADD, DIGIT_3, DIGIT_0, SIN, EQUALS);
        assertDisplay("25", CalculatorState.AngleMode.DEG, OPEN_PAREN, DIGIT_2, ADD, DIGIT_3, CLOSE_PAREN, SQUARE);

        // Nested parentheses
        assertDisplay("46", CalculatorState.AngleMode.DEG,
            DIGIT_2, MULTIPLY, OPEN_PAREN, DIGIT_3, ADD, OPEN_PAREN, DIGIT_4, MULTIPLY, DIGIT_5, CLOSE_PAREN, CLOSE_PAREN, EQUALS);

        // Repeated equals is idempotent
        CalculatorState rep = runSeq(CalculatorState.AngleMode.DEG, DIGIT_2, ADD, DIGIT_3, EQUALS, EQUALS);
        assertEquals("5", rep.getLowerDisplay());
        assertEquals("2+3", rep.getUpperDisplay());

        // Post-equals chained operator uses evaluated result: (2+3)*4 = 20
        assertDisplay("20", CalculatorState.AngleMode.DEG, DIGIT_2, ADD, DIGIT_3, EQUALS, MULTIPLY, DIGIT_4, EQUALS);

        // Post-equals new digit starts fresh calculation
        assertDisplay("7", CalculatorState.AngleMode.DEG, DIGIT_2, ADD, DIGIT_3, EQUALS, DIGIT_7);

        // Backspace during exponent entry
        assertDisplay("150", CalculatorState.AngleMode.DEG, DIGIT_1, DECIMAL, DIGIT_5, EXP_SCI, DIGIT_3, BACKSPACE, DIGIT_2, EQUALS);

        // Operator replacement
        assertDisplay("6", CalculatorState.AngleMode.DEG, DIGIT_2, ADD, MULTIPLY, DIGIT_3, EQUALS);

        // Excessive decimal points ignored
        assertDisplay("1.23", CalculatorState.AngleMode.DEG, DIGIT_1, DECIMAL, DIGIT_2, DECIMAL, DIGIT_3);

        // Unbalanced parentheses
        assertError(CalculatorError.INVALID_SYNTAX, CalculatorState.AngleMode.DEG, OPEN_PAREN, DIGIT_2, ADD, DIGIT_3, EQUALS);
        assertError(CalculatorError.INVALID_SYNTAX, CalculatorState.AngleMode.DEG, DIGIT_2, CLOSE_PAREN);
    }

    // --- 5. Mandatory Invalid-Input Tests ---

    @Test
    @DisplayName("Mandatory invalid inputs produce controlled typed errors and recover on C")
    void testMandatoryInvalidInputs() {
        assertError(CalculatorError.DIVIDE_BY_ZERO, CalculatorState.AngleMode.DEG, DIGIT_1, DIVIDE, DIGIT_0, EQUALS);
        assertError(CalculatorError.INVALID_FACTORIAL, CalculatorState.AngleMode.DEG, DIGIT_1, NEGATE, FACTORIAL);
        assertError(CalculatorError.INVALID_FACTORIAL, CalculatorState.AngleMode.DEG, DIGIT_5, DECIMAL, DIGIT_5, FACTORIAL);
        assertError(CalculatorError.INVALID_DOMAIN, CalculatorState.AngleMode.DEG, DIGIT_1, NEGATE, SQRT);
        assertError(CalculatorError.INVALID_LOGARITHM, CalculatorState.AngleMode.DEG, DIGIT_0, LN);
        assertError(CalculatorError.INVALID_LOGARITHM, CalculatorState.AngleMode.DEG, DIGIT_5, NEGATE, LOG10);
        assertError(CalculatorError.INVALID_LOGARITHM, CalculatorState.AngleMode.DEG, DIGIT_8, LOG_BASE, DIGIT_1, EQUALS);
        assertError(CalculatorError.INVALID_TRIG_INPUT, CalculatorState.AngleMode.DEG, DIGIT_2, ASIN);
        assertError(CalculatorError.INVALID_TRIG_INPUT, CalculatorState.AngleMode.DEG, DIGIT_2, NEGATE, ACOS);
        assertError(CalculatorError.INVALID_DOMAIN, CalculatorState.AngleMode.DEG, DIGIT_0, ACOSH);
        assertError(CalculatorError.INVALID_DOMAIN, CalculatorState.AngleMode.DEG, DIGIT_1, ATANH);
        assertError(CalculatorError.INVALID_ROOT, CalculatorState.AngleMode.DEG, DIGIT_8, YROOT, DIGIT_0, EQUALS);
        assertError(CalculatorError.INVALID_ROOT, CalculatorState.AngleMode.DEG, DIGIT_1, DIGIT_6, NEGATE, YROOT, DIGIT_2, EQUALS);
        assertError(CalculatorError.INVALID_TRIG_INPUT, CalculatorState.AngleMode.DEG, DIGIT_9, DIGIT_0, TAN);
        assertError(CalculatorError.OVERFLOW, CalculatorState.AngleMode.DEG, DIGIT_1, DIGIT_7, DIGIT_1, FACTORIAL);
        assertError(CalculatorError.UNDERFLOW, CalculatorState.AngleMode.DEG,
            DIGIT_1, EXP_SCI, DIGIT_2, DIGIT_0, DIGIT_0, NEGATE, MULTIPLY, DIGIT_1, EXP_SCI, DIGIT_2, DIGIT_0, DIGIT_0, NEGATE, EQUALS);

        // Clear after error recovers cleanly, and keys before Clear are ignored
        CalculatorState s = runSeq(CalculatorState.AngleMode.DEG, DIGIT_1, DIVIDE, DIGIT_0, EQUALS, DIGIT_5, CLEAR, DIGIT_9);
        assertFalse(s.isError());
        assertEquals("9", s.getLowerDisplay());
    }

    // --- 6. Memory Operations Tests ---

    @Test
    @DisplayName("Memory operations: MC, MR, MS, M+, M-, indicator state")
    void testMemoryOperations() {
        CalculatorState s = new CalculatorState();
        assertFalse(s.hasMemory());

        s.press(DIGIT_5);
        s.press(MS);
        assertTrue(s.hasMemory());

        s.press(CLEAR);
        assertEquals("0", s.getLowerDisplay());
        assertTrue(s.hasMemory());

        s.press(MR);
        assertEquals("5", s.getLowerDisplay());

        s.press(DIGIT_3);
        s.press(M_PLUS);
        s.press(DIGIT_2);
        s.press(M_MINUS);
        s.press(MR);
        assertEquals("6", s.getLowerDisplay());

        // Memory recall inside expression
        s.press(CLEAR);
        s.press(DIGIT_4);
        s.press(ADD);
        s.press(MR);
        s.press(EQUALS);
        assertEquals("10", s.getLowerDisplay());

        s.press(MC);
        assertFalse(s.hasMemory());
        s.press(MR);
        assertEquals("0", s.getLowerDisplay());
    }

    // --- 7. Property-Based & Fuzz Tests ---

    @Test
    @DisplayName("Mathematical identities and randomized button fuzzing")
    void testPropertiesAndFuzz() {
        for (int i = -20; i <= 20; i++) {
            BigDecimal x = BigDecimal.valueOf(i);
            assertEquals(0, CalculatorEngine.evaluateBinary(CalculatorOperation.ADD, x, BigDecimal.ZERO).compareTo(x));
            assertEquals(0, CalculatorEngine.evaluateBinary(CalculatorOperation.MULTIPLY, x, BigDecimal.ONE).compareTo(x));
            assertEquals(0, CalculatorEngine.evaluateBinary(CalculatorOperation.SUBTRACT, x, x).compareTo(BigDecimal.ZERO));
            assertTrue(CalculatorEngine.evaluateUnary(CalculatorOperation.ABS, x, true).compareTo(BigDecimal.ZERO) >= 0);

            BigDecimal sq = CalculatorEngine.evaluateUnary(CalculatorOperation.SQUARE, x, true);
            BigDecimal sqrtSq = CalculatorEngine.evaluateUnary(CalculatorOperation.SQRT, sq, true);
            assertEquals(0, sqrtSq.compareTo(x.abs()));

            BigDecimal sinX = CalculatorEngine.evaluateUnary(CalculatorOperation.SIN, x, true);
            BigDecimal cosX = CalculatorEngine.evaluateUnary(CalculatorOperation.COS, x, true);
            double pyth = sinX.doubleValue() * sinX.doubleValue() + cosX.doubleValue() * cosX.doubleValue();
            assertEquals(1.0, pyth, 1e-10);
        }

        // Randomized button fuzzing: must never throw an unhandled exception
        CalculatorKey[] allKeys = CalculatorKey.values();
        Random rnd = new Random(42L);
        CalculatorState fuzz = new CalculatorState();
        for (int i = 0; i < 500; i++) {
            CalculatorKey k = allKeys[rnd.nextInt(allKeys.length)];
            assertDoesNotThrow(() -> fuzz.press(k));
        }
    }

    // --- 8. Swing UI Integration Test ---

    @Test
    @DisplayName("Swing UI button clicks project CalculatorState accurately")
    void testSwingUiInteractions() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JFrame dummyOwner = new JFrame();
            ScientificCalculator calc = new ScientificCalculator(dummyOwner);
            try {
                // Click 200 % 10 =
                calc.getButtonForKey(DIGIT_2).doClick();
                calc.getButtonForKey(DIGIT_0).doClick();
                calc.getButtonForKey(DIGIT_0).doClick();
                calc.getButtonForKey(PERCENT).doClick();
                calc.getButtonForKey(DIGIT_1).doClick();
                calc.getButtonForKey(DIGIT_0).doClick();
                calc.getButtonForKey(EQUALS).doClick();

                assertEquals("20", calc.getMainDisplayText());
                assertEquals("200%10", calc.getHistoryDisplayText());

                // Memory indicator check
                calc.getButtonForKey(MS).doClick();
                assertEquals("M", calc.getMemoryIndicatorText());
                calc.getButtonForKey(MC).doClick();
                assertEquals(" ", calc.getMemoryIndicatorText());
            } finally {
                calc.dispose();
                dummyOwner.dispose();
            }
        });
    }
}
