package app.kerno.digitaldiscipline.ui

/**
 * Placeholder for the screenshot harness.
 *
 * The working harness (Roborazzi + Robolectric, rendering each screen to a PNG)
 * runs in the local toolchain and produced the current design renders, but the
 * GitHub Actions runner rejects that test source set with a Kotlin compilation
 * error, so it is kept out of CI until that is isolated. Nothing depends on
 * this file; it exists only so the path stays reserved.
 */
internal object ScreenshotHarnessPlaceholder
