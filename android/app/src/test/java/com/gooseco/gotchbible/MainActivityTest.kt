package com.gooseco.gotchbible

import android.app.Dialog
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Duration

/**
 * Covers the Android 15/16 changes: Back during a workout (predictive back),
 * rotation without losing the workout, and the landscape layout.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp-port")
class MainActivityTest {

    private lateinit var controller: ActivityController<MainActivity>
    private val activity get() = controller.get()

    @Before
    fun setUp() {
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    }

    @After
    fun tearDown() {
        ShadowDialog.reset()
    }

    private fun <T : View> view(id: Int): T = activity.findViewById(id)

    private fun idle(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    /** Starts a workout and waits for the 3-2-1 countdown to finish. */
    private fun startWorkout() {
        view<View>(R.id.startButton).performClick()
        idle(5_000)
    }

    private fun latestDialog(): Dialog? = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }

    @Test
    fun back_onMenu_closesTheApp() {
        activity.onBackPressedDispatcher.onBackPressed()

        assertTrue(activity.isFinishing)
    }

    @Test
    fun back_duringWorkout_asksBeforeLeaving() {
        startWorkout()

        activity.onBackPressedDispatcher.onBackPressed()

        assertFalse("Back must not close the app mid-workout", activity.isFinishing)
        assertTrue("Back should show the Back to Menu dialog", latestDialog() != null)
        assertEquals(View.VISIBLE, view<View>(R.id.workoutLayout).visibility)
    }

    @Test
    fun back_duringCountdown_isIgnored() {
        view<View>(R.id.startButton).performClick()
        idle(500)

        activity.onBackPressedDispatcher.onBackPressed()

        assertFalse(activity.isFinishing)
        assertNull("No dialog during the countdown", latestDialog())
    }

    @Test
    fun backToMenu_afterConfirming_reenablesNormalBack() {
        startWorkout()
        activity.onBackPressedDispatcher.onBackPressed()
        (latestDialog() as androidx.appcompat.app.AlertDialog)
            .getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        idle(100)
        assertEquals(View.VISIBLE, view<View>(R.id.menuLayout).visibility)

        activity.onBackPressedDispatcher.onBackPressed()

        assertTrue(activity.isFinishing)
    }

    @Test
    fun rotation_keepsTheWorkoutAndSwitchesToLandscapeLayout() {
        startWorkout()
        val workout = view<View>(R.id.workoutLayout)
        workout.performClick()
        workout.performClick()
        idle(500)
        val progress = view<TextView>(R.id.progressText).text.toString()
        assertEquals("Card 3 of 52", progress)
        val before = activity

        RuntimeEnvironment.setQualifiers("w891dp-h411dp-land")
        controller.configurationChange()
        idle(100)

        assertSame("The activity must not be recreated", before, activity)
        assertEquals(progress, view<TextView>(R.id.progressText).text.toString())
        assertEquals(View.VISIBLE, view<View>(R.id.workoutLayout).visibility)
        val cardParams = view<View>(R.id.cardDisplay).layoutParams as ConstraintLayout.LayoutParams
        assertEquals(R.id.workoutCenterGuide, cardParams.endToStart)

        RuntimeEnvironment.setQualifiers("w411dp-h891dp-port")
        controller.configurationChange()
        idle(100)

        val portraitParams = view<View>(R.id.cardDisplay).layoutParams as ConstraintLayout.LayoutParams
        assertEquals(ConstraintLayout.LayoutParams.PARENT_ID, portraitParams.endToEnd)
        assertEquals(progress, view<TextView>(R.id.progressText).text.toString())
    }
}
