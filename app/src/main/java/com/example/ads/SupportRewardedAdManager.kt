package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAds.UnityAdsInitializationError
import com.unity3d.ads.UnityAds.UnityAdsLoadError
import com.unity3d.ads.UnityAds.UnityAdsShowCompletionState
import com.unity3d.ads.UnityAds.UnityAdsShowError
import com.unity3d.ads.UnityAdsShowOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

sealed interface SupportAdState {
    data object Idle : SupportAdState
    data object Loading : SupportAdState
    data object Showing : SupportAdState
    data object Completed : SupportAdState
    data object Cancelled : SupportAdState
    data class Failed(
        val message: String = SupportRewardedAdManager.UNAVAILABLE_MESSAGE
    ) : SupportAdState
}

interface UnityAdsGateway {
    fun isInitialized(): Boolean
    fun initialize(
        context: Context,
        gameId: String,
        testMode: Boolean,
        listener: IUnityAdsInitializationListener
    )
    fun load(placementId: String, listener: IUnityAdsLoadListener)
    fun show(activity: Activity, placementId: String, listener: IUnityAdsShowListener)
}

object LiveUnityAdsGateway : UnityAdsGateway {
    override fun isInitialized(): Boolean = UnityAds.isInitialized

    override fun initialize(
        context: Context,
        gameId: String,
        testMode: Boolean,
        listener: IUnityAdsInitializationListener
    ) {
        UnityAds.initialize(context, gameId, testMode, listener)
    }

    override fun load(placementId: String, listener: IUnityAdsLoadListener) {
        UnityAds.load(placementId, listener)
    }

    override fun show(activity: Activity, placementId: String, listener: IUnityAdsShowListener) {
        UnityAds.show(activity, placementId, UnityAdsShowOptions(), listener)
    }
}

class SupportRewardedAdManager(
    context: Context,
    private val gateway: UnityAdsGateway = LiveUnityAdsGateway,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val testMode: Boolean = BuildConfig.DEBUG,
    private val loadTimeoutMs: Long = 15_000L
) {
    private val appContext = context.applicationContext

    private val _state = MutableStateFlow<SupportAdState>(SupportAdState.Idle)
    val state: StateFlow<SupportAdState> = _state.asStateFlow()

    private var isInitializing = false
    private var isLoading = false
    private var isAdLoaded = false
    private var pendingShowAfterLoad = false
    private var pendingActivityRef: WeakReference<Activity>? = null
    private var timeoutJob: Job? = null

    fun prepareRewardedAd() {
        scope.launch {
            if (_state.value is SupportAdState.Showing) return@launch
            if (!gateway.isInitialized()) {
                if (!isInitializing) {
                    initializeInternal()
                }
            } else if (!isAdLoaded && !isLoading) {
                loadInternal()
            }
        }
    }

    fun watchRewardedAd(activity: Activity?) {
        scope.launch {
            if (_state.value is SupportAdState.Loading || _state.value is SupportAdState.Showing) {
                return@launch
            }
            if (activity == null || activity.isFinishing || activity.isDestroyed) {
                pendingShowAfterLoad = false
                _state.value = SupportAdState.Failed(UNAVAILABLE_MESSAGE)
                return@launch
            }

            pendingActivityRef = WeakReference(activity)

            if (gateway.isInitialized() && isAdLoaded) {
                pendingShowAfterLoad = false
                isAdLoaded = false
                showInternal(activity)
                return@launch
            }

            pendingShowAfterLoad = true
            _state.value = SupportAdState.Loading
            startLoadTimeout()

            if (!gateway.isInitialized()) {
                if (!isInitializing) {
                    initializeInternal()
                }
            } else if (!isLoading) {
                loadInternal()
            }
        }
    }

    fun dismissFeedback() {
        scope.launch {
            if (_state.value is SupportAdState.Completed ||
                _state.value is SupportAdState.Cancelled ||
                _state.value is SupportAdState.Failed
            ) {
                _state.value = SupportAdState.Idle
            }
        }
    }

    fun clear() {
        timeoutJob?.cancel()
        timeoutJob = null
        pendingActivityRef = null
    }

    private fun startLoadTimeout() {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(loadTimeoutMs)
            if (pendingShowAfterLoad && _state.value is SupportAdState.Loading) {
                pendingShowAfterLoad = false
                isInitializing = false
                isLoading = false
                isAdLoaded = false
                pendingActivityRef = null
                _state.value = SupportAdState.Failed(UNAVAILABLE_MESSAGE)
            }
        }
    }

    private fun cancelLoadTimeout() {
        timeoutJob?.cancel()
        timeoutJob = null
    }

    private fun initializeInternal() {
        isInitializing = true
        try {
            gateway.initialize(
                appContext,
                UNITY_GAME_ID,
                testMode,
                object : IUnityAdsInitializationListener {
                    override fun onInitializationComplete() {
                        scope.launch {
                            isInitializing = false
                            loadInternal()
                        }
                    }

                    override fun onInitializationFailed(
                        error: UnityAdsInitializationError?,
                        message: String?
                    ) {
                        Log.w(TAG, "Unity Ads init failed: $error - $message")
                        scope.launch {
                            isInitializing = false
                            isAdLoaded = false
                            cancelLoadTimeout()
                            if (pendingShowAfterLoad) {
                                pendingShowAfterLoad = false
                                pendingActivityRef = null
                                _state.value = SupportAdState.Failed(UNAVAILABLE_MESSAGE)
                            }
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Unity Ads init threw exception", t)
            isInitializing = false
            cancelLoadTimeout()
            if (pendingShowAfterLoad) {
                pendingShowAfterLoad = false
                pendingActivityRef = null
                _state.value = SupportAdState.Failed(UNAVAILABLE_MESSAGE)
            }
        }
    }

    private fun loadInternal() {
        if (isLoading) return
        isLoading = true
        try {
            gateway.load(
                REWARDED_PLACEMENT_ID,
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(placementId: String?) {
                        scope.launch {
                            isLoading = false
                            isAdLoaded = true
                            cancelLoadTimeout()
                            if (pendingShowAfterLoad) {
                                pendingShowAfterLoad = false
                                val activity = pendingActivityRef?.get()
                                pendingActivityRef = null
                                if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
                                    isAdLoaded = false
                                    showInternal(activity)
                                } else {
                                    _state.value = SupportAdState.Failed(UNAVAILABLE_MESSAGE)
                                }
                            }
                        }
                    }

                    override fun onUnityAdsFailedToLoad(
                        placementId: String?,
                        error: UnityAdsLoadError?,
                        message: String?
                    ) {
                        Log.w(TAG, "Unity Ads failed to load $placementId: $error - $message")
                        scope.launch {
                            isLoading = false
                            isAdLoaded = false
                            cancelLoadTimeout()
                            if (pendingShowAfterLoad) {
                                pendingShowAfterLoad = false
                                pendingActivityRef = null
                                _state.value = SupportAdState.Failed(UNAVAILABLE_MESSAGE)
                            }
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Unity Ads load threw exception", t)
            isLoading = false
            isAdLoaded = false
            cancelLoadTimeout()
            if (pendingShowAfterLoad) {
                pendingShowAfterLoad = false
                pendingActivityRef = null
                _state.value = SupportAdState.Failed(UNAVAILABLE_MESSAGE)
            }
        }
    }

    private fun showInternal(activity: Activity) {
        _state.value = SupportAdState.Showing
        try {
            gateway.show(
                activity,
                REWARDED_PLACEMENT_ID,
                object : IUnityAdsShowListener {
                    override fun onUnityAdsShowFailure(
                        placementId: String?,
                        error: UnityAdsShowError?,
                        message: String?
                    ) {
                        Log.w(TAG, "Unity Ads show failure $placementId: $error - $message")
                        scope.launch {
                            isAdLoaded = false
                            _state.value = SupportAdState.Failed(UNAVAILABLE_MESSAGE)
                        }
                    }

                    override fun onUnityAdsShowStart(placementId: String?) {
                        scope.launch {
                            isAdLoaded = false
                            _state.value = SupportAdState.Showing
                        }
                    }

                    override fun onUnityAdsShowClick(placementId: String?) = Unit

                    override fun onUnityAdsShowComplete(
                        placementId: String?,
                        state: UnityAdsShowCompletionState?
                    ) {
                        scope.launch {
                            isAdLoaded = false
                            _state.value = if (state == UnityAdsShowCompletionState.COMPLETED) {
                                SupportAdState.Completed
                            } else {
                                SupportAdState.Cancelled
                            }
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Unity Ads show threw exception", t)
            isAdLoaded = false
            _state.value = SupportAdState.Failed(UNAVAILABLE_MESSAGE)
        }
    }

    companion object {
        private const val TAG = "SupportRewardedAd"
        const val UNITY_GAME_ID = "800525945"
        const val REWARDED_PLACEMENT_ID = "BP_Rewarded_Android"
        const val UNAVAILABLE_MESSAGE = "No ad available right now. Please try again later."
    }
}
