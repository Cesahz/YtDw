## Summary

Describe the change, the problem it solves, and the rationale behind the approach.

## Related issue

- Closes # (if applicable)

## Checklist

- [ ] Targets `develop` (not `main`).
- [ ] `./gradlew :core:test :app:testDebugUnitTest :app:lintDebug --no-daemon` passes with 0 errors and 0 Kotlin warnings (`allWarningsAsErrors = true`).
- [ ] `python3 -m unittest discover -s scripts -p "test_*.py" -v` passes (required if `scripts/` or the OTA updater was touched).
- [ ] Room schema changes use strictly additive migrations with exported schema JSON (never `fallbackToDestructiveMigration()`).
- [ ] Battery and CPU budget respected (no double `ReactiveOledBackground`, no idle polling in `onStop`, DSP effects released on flat EQ).
- [ ] Commits follow lowercase Conventional Commits without emojis; no secrets, APKs/AABs, keystores, or local workstation paths are included.

## Notes for reviewers

Include test coverage details, screenshots/recordings for UI changes, or device validation notes if applicable.
