package com.satiiish.smartpdf

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLaunchUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeDashboardDisplaysAllCorePdfToolCardsAndNavigates() {
        composeRule.onNodeWithText("PDFHelperr").assertIsDisplayed()
        composeRule.onNodeWithText("Pick PDF from Device").assertIsDisplayed()
        composeRule.onNodeWithText("Merge PDFs").assertIsDisplayed()
        composeRule.onNodeWithText("Split & Organize").assertIsDisplayed()
        composeRule.onNodeWithText("Compress PDF").assertIsDisplayed()
        composeRule.onNodeWithText("On-Device OCR").assertIsDisplayed()

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
        composeRule.onNodeWithText("Privacy & Data Safety").assertIsDisplayed()
    }
}
