package com.wallet.expensetracker

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WalletLaunchUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun firstRunCanContinueRecordExpenseAndNavigate() {
        composeRule.onNodeWithText("A clearer view of your money.").assertIsDisplayed()
        composeRule.onNodeWithText("Get started").performClick()
        composeRule.onNodeWithText("Budget pulse").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Add transaction").performClick()
        composeRule.onNodeWithText("New transaction").assertIsDisplayed()
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("125.50")
        composeRule.onAllNodes(hasSetTextAction())[1].performTextInput("Lunch")
        composeRule.onNodeWithText("Save transaction").performClick()
        composeRule.onNodeWithText("Lunch").assertIsDisplayed()

        composeRule.onNodeWithText("Activity").performClick()
        composeRule.onNodeWithText("Search transactions").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Settings").performClick()
        composeRule.onNodeWithText("Make Wallet feel like yours.").assertIsDisplayed()
        composeRule.onNodeWithText("Dark").performClick()
        composeRule.onNodeWithText("System").performClick()
    }
}
