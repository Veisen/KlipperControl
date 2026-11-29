package cz.klipper.klippercontrol.auto

import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.InputDevice
import android.view.MotionEvent
import android.view.Surface
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface as ComposeSurface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import cz.klipper.klippercontrol.CarOverlayContainer
import cz.klipper.klippercontrol.CarOverlayHost
import cz.klipper.klippercontrol.CrashReportDialog
import cz.klipper.klippercontrol.LocalCarOverlayHost
import cz.klipper.klippercontrol.LocalIsCarSurface
import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.R
import cz.klipper.klippercontrol.U1ControlApp

class CarFullAppScreen(carContext: CarContext) : Screen(carContext) {
    private val overlayHost = CarOverlayHost()
    private val requestedTab = mutableStateOf<Int?>(null)
    private val visibleAreaState = mutableStateOf(Rect())
    private val surfaceWidthState = mutableIntStateOf(0)
    private val surfaceHeightState = mutableIntStateOf(0)
    private val effectiveDpiState = mutableIntStateOf(160)

    private val surfaceController = CarSurfaceController(
        carContext = carContext,
        overlayHost = overlayHost,
        requestedTab = requestedTab,
        visibleAreaState = visibleAreaState,
        surfaceWidthState = surfaceWidthState,
        surfaceHeightState = surfaceHeightState,
        effectiveDpiState = effectiveDpiState
    )

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (overlayHost.dismissTop()) return
            isEnabled = false
            carContext.onBackPressedDispatcher.onBackPressed()
            isEnabled = true
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                PrinterSession.setCarActive(true)
                CarPrinterHelper.ensureSessionInitialized(carContext)
                carContext.getCarService(AppManager::class.java)
                    .setSurfaceCallback(surfaceController)
                carContext.onBackPressedDispatcher.addCallback(owner, backCallback)
            }

            override fun onStart(owner: LifecycleOwner) {
                PrinterSession.setCarActive(true)
                CarPrinterHelper.ensureSessionInitialized(carContext)
            }

            override fun onResume(owner: LifecycleOwner) {
                PrinterSession.setCarActive(true)
                CarPrinterHelper.ensureSessionInitialized(carContext)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                PrinterSession.setCarActive(false)
                runCatching {
                    carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
                }
                surfaceController.release()
            }
        })
    }

    override fun onGetTemplate(): Template {
        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setIcon(
                        CarIcon.Builder(
                            IconCompat.createWithResource(carContext, R.drawable.ic_car_back)
                        ).build()
                    )
                    .setOnClickListener {
                        if (!overlayHost.dismissTop()) {
                            requestedTab.value = 0
                        }
                    }
                    .build()
            )
            .build()

        val builder = NavigationTemplate.Builder()
            .setActionStrip(actionStrip)

        if (carContext.carAppApiLevel >= 2) {
            val mapStrip = ActionStrip.Builder()
                .addAction(Action.PAN)
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_car_arrow_up)
                            ).build()
                        )
                        .setOnClickListener { surfaceController.scrollStep(up = true) }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_car_arrow_down)
                            ).build()
                        )
                        .setOnClickListener { surfaceController.scrollStep(up = false) }
                        .build()
                )
                .build()
            builder.setMapActionStrip(mapStrip)
            builder.setPanModeListener { isPan ->
                if (!isPan) {
                    surfaceController.endScrollGesture()
                }
            }
        }

        return builder.build()
    }
}

private class CarSurfaceController(
    private val carContext: CarContext,
    private val overlayHost: CarOverlayHost,
    private val requestedTab: MutableState<Int?>,
    private val visibleAreaState: MutableState<Rect>,
    private val surfaceWidthState: MutableIntState,
    private val surfaceHeightState: MutableIntState,
    private val effectiveDpiState: MutableIntState
) : SurfaceCallback {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: CarComposePresentation? = null
    private var currentSurface: Surface? = null
    private var surfaceW = 0
    private var surfaceH = 0
    private var effectiveDpi = 160
    private var wakeLock: PowerManager.WakeLock? = null

    private var scrollActive = false
    private var scrollDownTime = 0L
    private var scrollX = 0f
    private var scrollY = 0f
    private var hasLastContentClick = false
    private var lastContentClickX = 0f
    private var lastContentClickY = 0f
    private val endScrollRunnable = Runnable { endScrollGesture() }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        runCatching {
            val wl = wakeLock ?: (carContext.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KlipperControl:CarSession")
                .apply {
                    setReferenceCounted(false)
                    wakeLock = this
                }
            if (!wl.isHeld) {
                wl.acquire(6 * 60 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
    }

    private fun computeEffectiveDpi(width: Int, rawDpi: Int): Int {
        val base = rawDpi.coerceAtLeast(120)
        val scaled = (width * 160f / 860f).toInt()
        return maxOf(base, scaled).coerceIn(140, 360)
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) = runOnMain {
        val surface = surfaceContainer.surface
        val w = surfaceContainer.width
        val h = surfaceContainer.height
        if (surface == null || w <= 0 || h <= 0) {
            tearDownDisplay()
            return@runOnMain
        }

        acquireWakeLock()
        CarPrinterHelper.ensureSessionInitialized(carContext)

        val nextDpi = computeEffectiveDpi(w, surfaceContainer.dpi)
        val existingVd = virtualDisplay
        val existingPres = presentation

        if (existingVd != null && existingPres != null && surfaceW == w && surfaceH == h && effectiveDpi == nextDpi) {
            if (currentSurface !== surface) {
                runCatching { existingVd.setSurface(surface) }
                currentSurface = surface
            }
            return@runOnMain
        }

        tearDownDisplay()

        currentSurface = surface
        surfaceW = w
        surfaceH = h
        effectiveDpi = nextDpi
        surfaceWidthState.intValue = w
        surfaceHeightState.intValue = h
        effectiveDpiState.intValue = nextDpi

        val dm = carContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
        val vd = dm.createVirtualDisplay(
            "KlipperCarDisplay",
            w,
            h,
            nextDpi,
            surface,
            flags
        )
        virtualDisplay = vd

        val pres = CarComposePresentation(
            carContext = carContext,
            display = vd.display,
            content = {
                CarRootComposeContent(
                    overlayHost = overlayHost,
                    requestedTab = requestedTab,
                    visibleArea = visibleAreaState.value,
                    surfaceWidth = surfaceWidthState.intValue,
                    surfaceHeight = surfaceHeightState.intValue,
                    effectiveDpi = effectiveDpiState.intValue
                )
            }
        )
        presentation = pres
        pres.show()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) = runOnMain {
        visibleAreaState.value = Rect(visibleArea)
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) = runOnMain {
        endScrollGesture()
        tearDownDisplay()
        releaseWakeLock()
    }

    override fun onClick(x: Float, y: Float) = runOnMain {
        val pres = presentation ?: return@runOnMain
        endScrollGesture()
        val vis = visibleAreaState.value
        val visLeft = if (!vis.isEmpty) vis.left.toFloat() else 0f
        val visWidth = if (!vis.isEmpty) vis.width().toFloat() else surfaceW.toFloat()
        if (x > visLeft + (visWidth * 0.14f)) {
            hasLastContentClick = true
            lastContentClickX = x
            lastContentClickY = y
        }
        val now = SystemClock.uptimeMillis()
        dispatchMotion(pres, MotionEvent.ACTION_DOWN, now, now, x, y)
        dispatchMotion(pres, MotionEvent.ACTION_UP, now, now + 15L, x, y)
    }

    override fun onScroll(distanceX: Float, distanceY: Float) = runOnMain {
        val pres = presentation ?: return@runOnMain
        mainHandler.removeCallbacks(endScrollRunnable)

        val (cx, cy) = scrollAnchor()
        if (!scrollActive) {
            scrollActive = true
            scrollDownTime = SystemClock.uptimeMillis()
            scrollX = cx
            scrollY = cy
            dispatchMotion(pres, MotionEvent.ACTION_DOWN, scrollDownTime, scrollDownTime, scrollX, scrollY)
        }

        var nextX = scrollX - distanceX
        var nextY = scrollY - distanceY
        val margin = 24f
        if (nextX < margin || nextX > surfaceW - margin || nextY < margin || nextY > surfaceH - margin) {
            val now = SystemClock.uptimeMillis()
            dispatchMotion(pres, MotionEvent.ACTION_UP, scrollDownTime, now, scrollX, scrollY)
            scrollDownTime = now + 4L
            scrollX = cx
            scrollY = cy
            dispatchMotion(pres, MotionEvent.ACTION_DOWN, scrollDownTime, scrollDownTime, scrollX, scrollY)
            nextX = (scrollX - distanceX).coerceIn(margin, (surfaceW - margin).coerceAtLeast(margin))
            nextY = (scrollY - distanceY).coerceIn(margin, (surfaceH - margin).coerceAtLeast(margin))
        }

        scrollX = nextX
        scrollY = nextY
        dispatchMotion(pres, MotionEvent.ACTION_MOVE, scrollDownTime, SystemClock.uptimeMillis(), scrollX, scrollY)
        mainHandler.postDelayed(endScrollRunnable, 150L)
    }

    override fun onFling(velocityX: Float, velocityY: Float) = runOnMain {
        endScrollGesture()
    }

    fun scrollStep(up: Boolean) = runOnMain {
        val pres = presentation ?: return@runOnMain
        endScrollGesture()
        val (cx, cy) = scrollAnchor()
        val deltaY = if (up) 260f else -260f
        val now = SystemClock.uptimeMillis()
        dispatchMotion(pres, MotionEvent.ACTION_DOWN, now, now, cx, cy)
        val steps = 4
        for (i in 1..steps) {
            val y = (cy + deltaY * (i / steps.toFloat()))
                .coerceIn(12f, (surfaceH - 12f).coerceAtLeast(12f))
            dispatchMotion(pres, MotionEvent.ACTION_MOVE, now, now + (i * 12L), cx, y)
        }
        val finalY = (cy + deltaY).coerceIn(12f, (surfaceH - 12f).coerceAtLeast(12f))
        dispatchMotion(pres, MotionEvent.ACTION_UP, now, now + 60L, cx, finalY)
    }

    fun endScrollGesture() {
        mainHandler.removeCallbacks(endScrollRunnable)
        val pres = presentation
        if (scrollActive && pres != null) {
            dispatchMotion(pres, MotionEvent.ACTION_UP, scrollDownTime, SystemClock.uptimeMillis(), scrollX, scrollY)
        }
        scrollActive = false
    }

    fun release() = runOnMain {
        endScrollGesture()
        tearDownDisplay()
        releaseWakeLock()
    }

    private fun scrollAnchor(): Pair<Float, Float> {
        val vis = visibleAreaState.value
        val centerX = if (!vis.isEmpty) {
            vis.exactCenterX().coerceIn(40f, (surfaceW - 40f).coerceAtLeast(40f))
        } else {
            (surfaceW * 0.6f).coerceAtLeast(40f)
        }
        val centerY = if (!vis.isEmpty) {
            vis.exactCenterY().coerceIn(40f, (surfaceH - 40f).coerceAtLeast(40f))
        } else {
            (surfaceH * 0.5f).coerceAtLeast(40f)
        }
        if (overlayHost.hasEntries || !hasLastContentClick) {
            return centerX to centerY
        }
        val minX = (if (!vis.isEmpty) vis.left + vis.width() * 0.16f else surfaceW * 0.16f)
        val maxX = (if (!vis.isEmpty) vis.right - 32f else surfaceW - 32f).coerceAtLeast(minX)
        val minY = (if (!vis.isEmpty) vis.top + 32f else 32f)
        val maxY = (if (!vis.isEmpty) vis.bottom - 32f else surfaceH - 32f).coerceAtLeast(minY)
        return lastContentClickX.coerceIn(minX, maxX) to lastContentClickY.coerceIn(minY, maxY)
    }

    private fun dispatchMotion(
        pres: Presentation,
        action: Int,
        downTime: Long,
        eventTime: Long,
        x: Float,
        y: Float
    ) {
        val ev = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        ev.source = InputDevice.SOURCE_TOUCHSCREEN
        try {
            pres.dispatchTouchEvent(ev)
        } finally {
            ev.recycle()
        }
    }

    private fun tearDownDisplay() {
        runCatching { virtualDisplay?.setSurface(null) }
        runCatching { presentation?.releasePresentation() }
        presentation = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        currentSurface = null
        surfaceW = 0
        surfaceH = 0
    }
}

@Composable
private fun CarRootComposeContent(
    overlayHost: CarOverlayHost,
    requestedTab: MutableState<Int?>,
    visibleArea: Rect,
    surfaceWidth: Int,
    surfaceHeight: Int,
    effectiveDpi: Int
) {
    val densityScale = (effectiveDpi.coerceAtLeast(120) / 160f)
    val safePadding = if (!visibleArea.isEmpty && surfaceWidth > 0 && surfaceHeight > 0) {
        val startDp = (visibleArea.left / densityScale).coerceAtLeast(0f)
        val rawTopDp = (visibleArea.top / densityScale).coerceAtLeast(0f)
        val rawEndDp = ((surfaceWidth - visibleArea.right) / densityScale).coerceAtLeast(0f)
        val bottomDp = ((surfaceHeight - visibleArea.bottom) / densityScale).coerceAtLeast(0f)
        // Top ActionStrip je jen malé kolečko vpravo nahoře — ušetříme ~60 dp výšky přes celou šířku
        val topDp = rawTopDp.coerceAtMost(8f)
        val endDp = if (rawTopDp > 20f) maxOf(rawEndDp, 72f) else rawEndDp
        PaddingValues(
            start = startDp.dp,
            top = topDp.dp,
            end = endDp.dp,
            bottom = bottomDp.dp
        )
    } else {
        PaddingValues(0.dp)
    }

    CompositionLocalProvider(LocalCarOverlayHost provides overlayHost) {
        MaterialTheme(colorScheme = darkColorScheme()) {
            ComposeSurface(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    U1ControlApp(
                        externalTabRequest = requestedTab.value,
                        onExternalTabHandled = { requestedTab.value = null },
                        carContentPadding = safePadding
                    )
                    CarOverlayContainer(overlayHost)
                    CrashReportDialog()
                }
            }
        }
    }
}

private class CarComposePresentation(
    private val carContext: CarContext,
    display: Display,
    private val content: @Composable () -> Unit
) : Presentation(carContext, display),
    LifecycleOwner,
    SavedStateRegistryOwner,
    ViewModelStoreOwner,
    ActivityResultRegistryOwner,
    OnBackPressedDispatcherOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private var composeViewRef: ComposeView? = null
    override val viewModelStore = ViewModelStore()

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override val onBackPressedDispatcher = OnBackPressedDispatcher { }

    override val activityResultRegistry: ActivityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?
        ) {
            CarToast.makeText(
                carContext,
                "Výběr souborů není v Android Auto podporován",
                CarToast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
        savedStateRegistryController.performRestore(savedInstanceState)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        val owner = this
        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                CompositionLocalProvider(
                    LocalIsCarSurface provides true,
                    LocalActivityResultRegistryOwner provides owner,
                    LocalOnBackPressedDispatcherOwner provides owner
                ) {
                    content()
                }
            }
        }
        composeViewRef = composeView
        window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(owner)
            decor.setViewTreeSavedStateRegistryOwner(owner)
            decor.setViewTreeViewModelStoreOwner(owner)
        }
        setContentView(composeView)
    }

    override fun onStart() {
        super.onStart()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onStop() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        super.onStop()
    }

    fun releasePresentation() {
        runCatching { composeViewRef?.disposeComposition() }
        composeViewRef = null
        runCatching { dismiss() }
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        viewModelStore.clear()
    }
}
