package com.wallet.expensetracker

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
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
        println("UI CHECK: onboarding")
        composeRule.onNodeWithText("A clearer view of your money.").assertIsDisplayed()
        composeRule.onNodeWithText("Get started").performClick()
        println("UI CHECK: home")
        composeRule.onNodeWithText("Budget pulse").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Add transaction").performClick()
        println("UI CHECK: transaction sheet")
        composeRule.onNodeWithText("New transaction").assertIsDisplayed()
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("125.50")
        composeRule.onAllNodes(hasSetTextAction())[1].performTextInput("Lunch")
        composeRule.onNodeWithText("Save transaction").performClick()
        println("UI CHECK: saved transaction")
        composeRule.onNodeWithText("Lunch").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Activity").performClick()
        println("UI CHECK: activity search")
        composeRule.onAllNodes(hasSetTextAction())[0].assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Settings").performClick()
        println("UI CHECK: settings")
        composeRule.onNodeWithText("Make Wallet feel like yours.").assertIsDisplayed()
        composeRule.onNodeWithText("Dark").performClick()
        composeRule.onNodeWithText("System").performClick()
    }
}
