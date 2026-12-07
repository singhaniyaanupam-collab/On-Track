package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.LocalFallbackPlannerRepository
import com.example.data.ThemePreferenceRepository
import com.example.domain.model.Priority
import com.example.ui.MainViewModel
import com.example.ui.theme.OnTrackTheme
import com.example.ui.welcome.WelcomeScreen
import com.example.ui.wizard.SetupWizardScreen
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `read app_name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("On Track", context.getString(R.string.app_name))
    }

    @Test
    fun `welcome screen displays tagline and create planner button`() {
        var clicked = false
        composeRule.setContent {
            OnTrackTheme {
                WelcomeScreen(
                    userDisplayName = "Alex",
                    onCreatePlannerClick = { clicked = true },
                    onSignOutClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Your Study Plan. Your Pace. Your Goals.").assertIsDisplayed()
        composeRule.onNodeWithTag("create_my_planner_button").performClick()
        composeRule.waitForIdle()
        assertTrue(clicked)
    }

    @Test
    fun `setup wizard allows adding subject with zero lectures and advancing`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = MainViewModel(
            repository = LocalFallbackPlannerRepository(),
            themeRepository = ThemePreferenceRepository(context),
            currentUserId = "test_uid"
        )
        vm.startFreshWizard()

        composeRule.setContent {
            OnTrackTheme {
                SetupWizardScreen(
                    step = 1,
                    draft = vm.wizardDraft.value,
                    isBusy = false,
                    feasibilityDialogReport = null,
                    onStepChange = vm::setWizardStep,
                    onClose = vm::exitWizard,
                    onSaveSubject = vm::addOrUpdateDraftSubject,
                    onDeleteSubject = vm::deleteDraftSubject,
                    onSetLectureDuration = vm::setDraftLectureDuration,
                    onSetTargetDate = vm::setDraftTargetDate,
                    onUpdateRoutine = vm::updateDraftRoutine,
                    onSetAttendsLive = vm::setDraftAttendsLiveClasses,
                    onSaveLiveClass = vm::addOrUpdateDraftLiveClass,
                    onDeleteLiveClass = vm::deleteDraftLiveClass,
                    onSaveActivity = vm::addOrUpdateDraftActivity,
                    onDeleteActivity = vm::deleteDraftActivity,
                    onUpdatePreferences = vm::updateDraftPreferences,
                    onEvaluateFeasibility = vm::evaluateDraftFeasibility,
                    onGenerateClick = vm::requestGenerateFromWizard,
                    onDismissFeasibilityDialog = vm::dismissFeasibilityDialog
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("No Subjects Added Yet").assertIsDisplayed()
        composeRule.onNodeWithTag("add_first_subject_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("subject_name_input").performTextInput("Organic Chemistry")
        composeRule.onNodeWithTag("subject_assignments_input").performTextInput("4")
        composeRule.onNodeWithTag("priority_chip_${Priority.HIGH.name}").performClick()
        composeRule.onNodeWithTag("save_subject_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, vm.wizardDraft.value.subjects.size)
        assertEquals(0, vm.wizardDraft.value.subjects.first().pendingLectures)
        assertEquals(4, vm.wizardDraft.value.subjects.first().pendingAssignments)
    }
}
