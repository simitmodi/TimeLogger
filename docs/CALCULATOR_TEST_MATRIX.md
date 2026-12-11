# Calculator Test Matrix

Executed via `.\run-tests.ps1` (`CalculatorReferenceTests.java`, JUnit 5.11.4):

| Test Group | Coverage | Result |
|---|---|---|
| `testMandatoryArithmetic` | `2+3=5`, `2+3*4=14`, `(2+3)*4=20`, `9-12=-3`, `10/4=2.5`, `0.1+0.2=0.3` | PASS |
| `testMandatoryTrigonometry` | `sin(30°)=0.5`, `cos(60°)=0.5`, `tan(45°)=1`, `asin(0.5)=30°`, `sin(π/2)=1` (Rad), `cos(π)=-1` (Rad) | PASS |
| `testMandatoryScientific` | `sqrt(144)`, `cbrt(-27)`, `2^3`, `2^-3`, `log10(1000)`, `ln(e)`, `log2(1024)`, `log_2(8)`, `8 yroot 3`, `e^0`, `10^-3`, `5!`, `0!`, `1/8` | PASS |
| `testMandatoryGateSpecific` | `200%10=20`, `17 mod 5=2`, `1.5 Exp 3=1500`, `2.5 Exp -4=0.00025`, chaining, nested parens, repeated `=`, post-`=` ops, Exp backspace, op replacement, unbalanced parens | PASS |
| `testMandatoryInvalidInputs` | `1/0`, `(-1)!`, `5.5!`, `sqrt(-1)`, `ln(0)`, `log(-5)`, `log_1(8)`, `asin(2)`, `acos(-2)`, `acosh(0)`, `atanh(1)`, `yroot 0`, `(-16) yroot 2`, `tan(90°)`, `171!`, underflow, `C` recovery | PASS |
| `testMemoryOperations` | `MC`, `MR`, `MS`, `M+`, `M-`, `hasMemory()` indicator, recall in expressions, clear-preserves-memory | PASS |
| `testPropertiesAndFuzz` | Additive/multiplicative identities, `abs`, `sqrt(x^2)=|x|`, `sin^2+cos^2=1`, 500-step randomized key fuzzing | PASS |
| `testSwingUiInteractions` | Real `ScientificCalculator` Swing `JButton.doClick()` projection, dual displays, `M` indicator | PASS |
