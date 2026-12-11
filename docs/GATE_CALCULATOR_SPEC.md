# GATE Virtual Scientific Calculator — Technical Specification

## 1. Architectural Overview
The calculator engine is decoupled from Swing UI components under `com.timelogger.calculator`:
- **`CalculatorKey`**: Typed enum of all 52 official GATE calculator keys + `MODE_DEG` / `MODE_RAD`.
- **`CalculatorOperation`**: Enumeration of unary and binary operations with precedence (`1` for `+`/`-`, `2` for `*`/`/`/`mod`/`%`, `3` for `^`/`yroot`/`logxBasey`) and associativity (`^` is right-associative; all others left-associative).
- **`CalculatorError` & `CalculatorException`**: Typed error model (`DIVIDE_BY_ZERO`, `INVALID_DOMAIN`, `OVERFLOW`, `UNDERFLOW`, `INVALID_SYNTAX`, `INVALID_FACTORIAL`, `INVALID_LOGARITHM`, `INVALID_ROOT`, `INVALID_TRIG_INPUT`).
- **`CalculatorEngine`**: Pure numerical evaluation using `BigDecimal` (`MathContext.DECIMAL128`) for arithmetic/factorials/integer-powers and numerically stable `double` evaluation with domain checks for transcendental functions.
- **`CalculatorParser`**: Shunting-yard evaluator over structured `ExprToken`s (`ValueToken`, `OperatorToken`, `ParenToken`) with explicit balanced-parenthesis validation.
- **`CalculatorFormatter`**: Normalizes `-0` to `"0"`, formats decimals up to 14 decimal places (plain string in `[1e-12, 1e16)`, scientific notation outside), and enforces `[1e-323, 1e308]` bounds.
- **`CalculatorState`**: Deterministic state machine exposing `press(CalculatorKey)`.
- **`ScientificCalculator`**: Swing `JDialog` (`820×540`) that projects `CalculatorState` without reading UI text fields for math.
- **Web Companion (`app.js` / `index.html`)**: Eval-free JavaScript state machine + shunting-yard evaluator mirroring the same GATE semantics.

## 2. Build & Test Commands
```powershell
# Run JUnit 5 test suite
.\run-tests.ps1

# Build JAR and update native launcher app folder
.\build-jar.ps1
```
