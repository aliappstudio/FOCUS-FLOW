package com.example

import android.app.Activity
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.ads.SupportAdState
import com.example.ads.SupportRewardedAdManager
import com.example.ads.UnityAdsGateway
import com.example.data.model.FocusNote
import com.example.data.model.FocusReminder
import com.example.data.model.FocusTask
import com.example.data.model.PlannerEvent
import com.example.data.model.UserProfile
import com.example.domain.ProductivityAnalytics
import com.example.ui.auth.OnboardingScreen
import com.example.ui.profile.ProfileAndSettingsScreen
import com.example.ui.theme.FocusFlowTheme
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36]) // Pinned to 36 per robolectric-testing skill
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appResources_matchFocusFlowIdentityAndDatabaseConfig() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("FocusFlow", context.getString(R.string.app_name))
        val dbId = context.getString(R.string.firestore_database_id)
        assertTrue(dbId.startsWith("ai-studio-android-focusflo-"))
    }

    @Test
    fun exportUserDataJson_containsUserAndWorkspaceCounts() {
        val json = ProductivityAnalytics.exportUserDataJson(
            profile = UserProfile(displayName = "Alex", email = "alex@example.com", timeZoneId = "UTC"),
            tasks = listOf(FocusTask(id = "t1", title = "Write tests")),
            events = emptyList<PlannerEvent>(),
            notes = listOf(FocusNote(id = "n1", title = "Ideas", pinned = true)),
            reminders = listOf(FocusReminder(id = "r1", title = "Standup")),
            sessions = emptyList(),
            habits = emptyList(),
            goals = emptyList(),
            milestones = emptyList()
        )
        assertTrue(json.contains("\"app\": \"FocusFlow\""))
        assertTrue(json.contains("\"displayName\": \"Alex\""))
        assertTrue(json.contains("\"Write tests\""))
        assertFalse(json.contains("null"))
    }

    @Test
    fun onboardingFlow_updatesNameAndSubmitsSettings() {
        var submittedName = ""
        var submittedFocusMins = 0
        var submittedDemo = true

        composeTestRule.setContent {
            FocusFlowTheme {
                OnboardingScreen(
                    profile = UserProfile(
                        userId = "u1",
                        displayName = "Initial Name",
                        focusMinutes = 25
                    ),
                    onComplete = { name, _, focusMins, _, demo ->
                        submittedName = name
                        submittedFocusMins = focusMins
                        submittedDemo = demo
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Personalize your workspace").assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_name_input").performScrollTo().performTextReplacement("Jordan")
        composeTestRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Set your focus rhythm").assertIsDisplayed()
        composeTestRule.onNodeWithText("30m").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()

        composeTestRule.waitForIdle()
        assertEquals("Jordan", submittedName)
        assertEquals(30, submittedFocusMins)
        assertEquals(false, submittedDemo)
    }

    @Test
    fun supportRewardedAdManager_handlesSuccessCancellationAndFailure() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val fakeGateway = FakeUnityAdsGateway()
        val manager = SupportRewardedAdManager(
            context = context,
            gateway = fakeGateway,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            testMode = true
        )

        // Background preload failure must stay Idle (never interrupt user)
        manager.prepareRewardedAd()
        ShadowLooper.idleMainLooper()
        assertEquals("800525945", fakeGateway.lastGameId)
        fakeGateway.initListener?.onInitializationComplete()
        ShadowLooper.idleMainLooper()
        assertEquals("BP_Rewarded_Android", fakeGateway.lastPlacementId)
        fakeGateway.loadListener?.onUnityAdsFailedToLoad("BP_Rewarded_Android", UnityAds.UnityAdsLoadError.NO_FILL, "no fill")
        ShadowLooper.idleMainLooper()
        assertEquals(SupportAdState.Idle, manager.state.value)

        // User tap -> Loading -> Loaded -> Showing -> Completed
        manager.watchRewardedAd(activity)
        ShadowLooper.idleMainLooper()
        assertEquals(SupportAdState.Loading, manager.state.value)
        fakeGateway.loadListener?.onUnityAdsAdLoaded("BP_Rewarded_Android")
        ShadowLooper.idleMainLooper()
        assertEquals(SupportAdState.Showing, manager.state.value)
        fakeGateway.showListener?.onUnityAdsShowComplete("BP_Rewarded_Android", UnityAds.UnityAdsShowCompletionState.COMPLETED)
        ShadowLooper.idleMainLooper()
        assertEquals(SupportAdState.Completed, manager.state.value)

        // Skipped ad -> Cancelled (must NOT emit Completed)
        manager.watchRewardedAd(activity)
        ShadowLooper.idleMainLooper()
        fakeGateway.loadListener?.onUnityAdsAdLoaded("BP_Rewarded_Android")
        ShadowLooper.idleMainLooper()
        fakeGateway.showListener?.onUnityAdsShowComplete("BP_Rewarded_Android", UnityAds.UnityAdsShowCompletionState.SKIPPED)
        ShadowLooper.idleMainLooper()
        assertEquals(SupportAdState.Cancelled, manager.state.value)

        // Load failure after user tap -> Failed with friendly message
        manager.watchRewardedAd(activity)
        ShadowLooper.idleMainLooper()
        fakeGateway.loadListener?.onUnityAdsFailedToLoad("BP_Rewarded_Android", UnityAds.UnityAdsLoadError.NO_FILL, "empty")
        ShadowLooper.idleMainLooper()
        assertEquals(
            SupportAdState.Failed("No ad available right now. Please try again later."),
            manager.state.value
        )
    }

    @Test
    fun profileSupportSection_displaysCopyButtonAndOnlyShowsSuccessOnCompletion() {
        var watchClicks = 0
        val currentState = androidx.compose.runtime.mutableStateOf<SupportAdState>(SupportAdState.Idle)

        composeTestRule.setContent {
            FocusFlowTheme {
                ProfileAndSettingsScreen(
                    profile = UserProfile(userId = "u1", displayName = "Sam"),
                    supportAdState = currentState.value,
                    onWatchSupportAd = { watchClicks++ },
                    onUpdatePreferences = { _, _ -> },
                    onExportDataJson = { "{}" },
                    onSignOut = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_lazy_column")
            .performScrollToNode(hasTestTag("support_focusflow_card"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("support_focusflow_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Support FocusFlow ❤️").assertIsDisplayed()
        composeTestRule.onNodeWithText("Enjoying FocusFlow? Watch a short ad to support our development. Thank you!").assertIsDisplayed()
        composeTestRule.onNodeWithTag("watch_support_ad_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_ad_success_banner").assertDoesNotExist()

        composeTestRule.onNodeWithTag("watch_support_ad_button").performClick()
        assertEquals(1, watchClicks)

        // Cancelled state does not show success banner
        currentState.value = SupportAdState.Cancelled
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_lazy_column")
            .performScrollToNode(hasTestTag("support_ad_cancelled_banner"))
        composeTestRule.onNodeWithTag("support_ad_cancelled_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_ad_success_banner").assertDoesNotExist()

        // Failed state shows unavailable message
        currentState.value = SupportAdState.Failed()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_lazy_column")
            .performScrollToNode(hasTestTag("support_ad_failed_banner"))
        composeTestRule.onNodeWithText("No ad available right now. Please try again later.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_ad_success_banner").assertDoesNotExist()

        // Completed state shows success banner
        currentState.value = SupportAdState.Completed
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_lazy_column")
            .performScrollToNode(hasTestTag("support_ad_success_banner"))
        composeTestRule.onNodeWithTag("support_ad_success_banner").assertIsDisplayed()
    }
}

private class FakeUnityAdsGateway : UnityAdsGateway {
    var initialized = false
    var lastGameId: String? = null
    var lastPlacementId: String? = null
    var initListener: IUnityAdsInitializationListener? = null
    var loadListener: IUnityAdsLoadListener? = null
    var showListener: IUnityAdsShowListener? = null

    override fun isInitialized(): Boolean = initialized

    override fun initialize(
        context: Context,
        gameId: String,
        testMode: Boolean,
        listener: IUnityAdsInitializationListener
    ) {
        lastGameId = gameId
        initListener = object : IUnityAdsInitializationListener {
            override fun onInitializationComplete() {
                initialized = true
                listener.onInitializationComplete()
            }

            override fun onInitializationFailed(error: UnityAds.UnityAdsInitializationError?, message: String?) {
                listener.onInitializationFailed(error, message)
            }
        }
    }

    override fun load(placementId: String, listener: IUnityAdsLoadListener) {
        lastPlacementId = placementId
        loadListener = listener
    }

    override fun show(activity: Activity, placementId: String, listener: IUnityAdsShowListener) {
        lastPlacementId = placementId
        showListener = listener
        listener.onUnityAdsShowStart(placementId)
    }
}
