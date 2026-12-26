package com.fretflow.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cold-start smoke test (emulator): proves FretFlowApplication, MainActivity,
 * the onboarding gate, Home scaffold, Song Library and Tab Library all
 * initialize without throwing. Any startup crash fails this test loudly.
 * Tests tolerate either order because install state persists between them.
 */
@RunWith(AndroidJUnit4::class)
class MainActivityLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun skipOnboardingIfPresent() {
        runCatching {
            composeRule.onNodeWithText("Skip", substring = true, ignoreCase = true)
                .assertExists()
                .performClick()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun coldStart_onboardingOrHome_showsRoadmapAfterSkip() {
        composeRule.waitForIdle()
        // Fresh install: onboarding gate. Warm install: straight to Home.
        val onboardingVisible = runCatching {
            composeRule.onNodeWithText("FRET FLOW 3D", substring = true, ignoreCase = true)
                .assertExists()
            true
        }.getOrDefault(false)
        if (onboardingVisible) skipOnboardingIfPresent()
        composeRule.waitForIdle()
        // Home scaffold with the v2 roadmap card.
        composeRule.onNodeWithText("YOUR 4-WEEK ROADMAP", substring = true, ignoreCase = true)
            .assertExists()
    }

    @Test
    fun homeQuickActions_openSongLibraryAndTabLibrary() {
        composeRule.waitForIdle()
        skipOnboardingIfPresent()
        composeRule.waitForIdle()
        // Song Library quick action -> first song title visible.
        composeRule.onNodeWithText("Song Library", substring = true, ignoreCase = true)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        // Song data loads asynchronously from assets: wait for it to land.
        composeRule.waitUntil(timeoutMillis = 20_000) {
            runCatching {
                composeRule.onNodeWithText("Chasing Cars", substring = true, ignoreCase = true)
                    .assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithText("Chasing Cars", substring = true, ignoreCase = true)
            .assertExists()
        // Back returns to Home without crashing.
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        // Tab Library quick action -> bundled exercises header visible.
        composeRule.onNodeWithText("Tab Player", substring = true, ignoreCase = true)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        // Tab samples also stream in from assets.
        composeRule.waitUntil(timeoutMillis = 20_000) {
            runCatching {
                composeRule.onNodeWithText("Bundled exercises", substring = true, ignoreCase = true)
                    .assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithText("Bundled exercises", substring = true, ignoreCase = true)
            .assertExists()
    }
}
