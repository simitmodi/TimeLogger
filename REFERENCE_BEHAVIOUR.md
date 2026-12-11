# Official GATE Virtual Calculator — Reference Behaviour

**Primary Reference**: Official TCS iON GATE Virtual Scientific Calculator  
**URL**: `https://www.tcsion.com/OnlineAssessment/ScientificCalculator/Calculator.html`  
**Verification Date**: 2026-12-11  
**Verification Method**: Live browser interaction (mouse clicks) + screenshot & Help modal inspection.

---

## 1. Visual Layout & Controls (`VERIFIED`)

- **Title Bar**: Blue header (`Scientific Calculator`), `Help` button (toggles instructions), `_` (minimize), `X` (close).
- **Dual Right-Aligned Displays**:
  - **Upper Display**: Expression / operation history (initially empty `""`).
  - **Lower Display**: Current entry / result (initially `"0"`).
  - **Memory Indicator**: `"M"` indicator shown when memory is stored.
- **Angle Mode**: `Deg` (selected by default) and `Rad` radio buttons.
- **Keypad Grid (6 rows × 11 columns)**:
  - **Row 0**: `mod`, `[Deg | Rad]`, `MC`, `MR`, `MS`, `M+`, `M-`
  - **Row 1**: `sinh`, `cosh`, `tanh`, `Exp`, `(`, `)`, `←` (2 cols, red), `C` (red), `+/-` (red), `√`
  - **Row 2**: `sinh⁻¹`, `cosh⁻¹`, `tanh⁻¹`, `log₂x`, `ln`, `log`, `7`, `8`, `9`, `/`, `%`
  - **Row 3**: `π`, `e`, `n!`, `log_y x`, `eˣ`, `10ˣ`, `4`, `5`, `6`, `*`, `1/x`
  - **Row 4**: `sin`, `cos`, `tan`, `xʸ`, `x³`, `x²`, `1`, `2`, `3`, `-`, `=` (2 rows tall, green)
  - **Row 5**: `sin⁻¹`, `cos⁻¹`, `tan⁻¹`, `ʸ√x`, `∛`, `|x|`, `0` (2 cols), `.`, `+`, *(lower half of `=`)*
- **Keyboard Input**: Completely disabled (`VERIFIED` via Help text: *"Keyboard operation is disabled."*).

---

## 2. Verified Button Sequences & Display Snapshots

| # | Input Sequence | Upper Display | Lower Display | Status |
|---|---|---|---|---|
| 1 | `200 → % → 10 → =` | `200%10` | `20` | `VERIFIED` |
| 2 | `17 → mod → 5 → =` | `17mod5` | `2` | `VERIFIED` |
| 3 | `1.5 → Exp → 3 → =` | `1.5e+3` | `1500` | `VERIFIED` |
| 4 | `2.5 → Exp → 4 → +/- → =` | `2.5e-4` | `0.00025` | `VERIFIED` |
| 5 | `8 → ʸ√x → 3 → =` | `8yroot3` | `2` | `VERIFIED` |
| 6 | `8 → log_y x → 2 → =` | `8logxBasey2` | `3` | `VERIFIED` |
| 7 | `5.5 → n!` | `fact(5.5)` | `287.8852778150451` *(Gamma in TCS iON; TimeLogger rejects non-integer factorial with controlled error)* | `VERIFIED` |
| 8 | `1 → +/- → n!` | `fact(-1)` | `Math Error` | `VERIFIED` |
| 9 | `171 → n!` | `fact(171)` | `Infinity` *(TimeLogger maps to Overflow error)* | `VERIFIED` |
| 10 | `1 → / → 0 → =` | `1/0` | `Infinity` *(TimeLogger maps to Divide-by-Zero error)* | `VERIFIED` |
| 11 | `1 → +/- → √` | `sqrt(-1)` | `NaN` *(TimeLogger maps to Invalid Domain error)* | `VERIFIED` |
| 12 | `0 → ln` | `ln(0)` | `-Infinity` *(TimeLogger maps to Invalid Logarithm error)* | `VERIFIED` |
| 13 | `2 → + → 3 → = → =` | `2+3` | `5` (repeated `=` is idempotent) | `VERIFIED` |
| 14 | `5 → MS → C → MR` | `""` | `5` (`M` indicator visible after `MS`) | `VERIFIED` |

---

## 3. Intentional Safety Enhancements vs. Raw JS TCS iON

While the official TCS iON web calculator leaks raw JavaScript `Infinity`, `-Infinity`, and `NaN` for division by zero, `ln(0)`, `sqrt(-1)`, and `171!`, and evaluates fractional factorials via a Gamma approximation:
1. **No `Infinity` / `NaN` Leakage**: TimeLogger's calculator engine intercepts all non-finite and domain-invalid results via a typed `CalculatorError` model (`DIVIDE_BY_ZERO`, `INVALID_DOMAIN`, `OVERFLOW`, `UNDERFLOW`, `INVALID_SYNTAX`, `INVALID_FACTORIAL`, `INVALID_LOGARITHM`, `INVALID_ROOT`, `INVALID_TRIG_INPUT`) and locks further entry until `C` is pressed.
2. **Strict Integer Factorial**: `n!` requires a non-negative integer `0 <= n <= 170` (using exact `BigInteger` / `BigDecimal` up to `20!` and high-precision `BigDecimal` up to `170!`, rejecting negative or fractional inputs with `INVALID_FACTORIAL` and `n > 170` with `OVERFLOW`).
3. **Exact Decimal Arithmetic**: Basic arithmetic (`+`, `-`, `*`, `/`, `%`, `mod`) uses `BigDecimal` (`MathContext.DECIMAL128`) so `0.1 + 0.2 = 0.3` exactly without IEEE-754 binary float drift.
