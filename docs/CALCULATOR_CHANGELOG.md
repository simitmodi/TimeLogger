# Calculator Changelog

## [2026-12-11] — GATE Calculator Overhaul
- Added `com.timelogger.calculator` package (`CalculatorKey`, `CalculatorOperation`, `CalculatorError`, `CalculatorException`, `CalculatorEngine`, `CalculatorParser`, `CalculatorFormatter`, `CalculatorState`).
- Refactored `ScientificCalculator.java` to project `CalculatorState` cleanly, added `"M"` memory indicator, fixed minimize button so it only hides the calculator dialog, and scoped keyboard blocking to when the calculator dialog is active.
- Replaced `eval()` in `src/main/resources/web/app.js` and updated `index.html` / `style.css` to a full 11-column eval-free GATE postfix calculator.
- Added JUnit 5 test suite (`CalculatorReferenceTests.java`) and `run-tests.ps1`.
- Verified live against `https://www.tcsion.com/OnlineAssessment/ScientificCalculator/Calculator.html` and documented in `REFERENCE_BEHAVIOUR.md` and `docs/`.
