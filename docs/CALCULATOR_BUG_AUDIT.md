# Calculator Bug Audit & Resolution Summary

| Defect | Root Cause in Legacy Code | Fix Implemented |
|---|---|---|
| **1. `%` and `mod` shared operator** | `mod` mapped to `%`, evaluated as Java remainder | Distinct `CalculatorOperation.PERCENT` (`a * b / 100`) and `CalculatorOperation.MOD` (`a.remainder(b)`) |
| **2. `Exp` unimplemented** | Fell through to digit concatenation | Dedicated `EntryMode.ENTERING_EXPONENT` with independent `+/-` sign toggle and `←` editing |
| **3. `ʸ√x` broken** | Generated `"yroot"` string not parsed as infix | Typed `CalculatorOperation.YROOT` in shunting-yard parser + odd/even/zero domain validation |
| **4. `logʸx` incomplete** | Unhandled in `handleInput` | Typed `CalculatorOperation.LOG_BASE` (`ln(x)/ln(y)`) with `x > 0, y > 0, y != 1` validation |
| **5. Factorial truncation** | `factorial((int) val)` truncated `5.9` to `5` | Strict integer check (`scale <= 0`), rejects `< 0` and fractional inputs, exact `BigDecimal` up to `170!`, `OVERFLOW` for `> 170` |
| **6. Unreliable parentheses** | Concatenated raw strings into `historyField` | Structured `ParenToken`s with `openParenCount` tracking and `(...)` group evaluation |
| **7. `Infinity` / `NaN` leakage** | IEEE-754 non-finite doubles reached display | Central `CalculatorError` model + error-state lock requiring `C` to recover |
| **8. Misleading `BigDecimal` precision** | `double` arithmetic, `BigDecimal` only at display | `BigDecimal(DECIMAL128)` for arithmetic, `%`, `mod`, integer powers, and `n!` |
| **9. UI text used as state** | `handleInput` parsed `historyField`/`displayField` | `CalculatorState` is the single source of truth; UI projects state |
| **10. Scientific chaining** | Unary functions overwrote `historyField` | `ValueToken` replacement preserves preceding operators and parenthesized groups |
| **11. Malformed parentheses** | `Parser.eat(')')` ignored missing closing paren | Explicit stack validation rejects unbalanced `(` or `)` with `INVALID_SYNTAX` |
| **12. Web calculator `eval()`** | `app.js` used `eval()` + prefix `Math.sin(` | Replaced with eval-free GATE postfix state machine + shunting-yard evaluator |
| **13. Minimize minimized parent** | `setState(ICONIFIED)` minimized `AppFrame` | Calculator minimize button now hides only the calculator dialog (`setVisible(false)`) |
