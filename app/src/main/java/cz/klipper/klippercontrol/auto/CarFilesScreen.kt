package cz.klipper.klippercontrol.auto

import android.graphics.Bitmap
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.RemoteFileItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CarFilesScreen(carContext: CarContext) : Screen(carContext) {
    private var files: List<RemoteFileItem> = emptyList()
    private var isLoading: Boolean = true
    private var errorText: String? = null
    private var page: Int = 0
    private val thumbs = mutableMapOf<String, Bitmap>()
    private val loadingThumbs = mutableSetOf<String>()

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                loadFiles()
            }
        })
    }

    private fun loadFiles() {
        isLoading = true
        errorText = null
        invalidate()
        PrinterSession.moonraker.listFiles("gcodes") { items, err ->
            isLoading = false
            errorText = err
            files = items.filter { item ->
                val lower = item.path.lowercase()
                lower.endsWith(".gcode") || lower.endsWith(".gco") || lower.endsWith(".g")
            }
            invalidate()
        }
    }

    private fun ensureThumb(path: String) {
        if (thumbs.containsKey(path) || loadingThumbs.contains(path)) return
        loadingThumbs.add(path)
        PrinterSession.moonraker.fetchGcodeThumbnail(path) { bmp ->
            loadingThumbs.remove(path)
            if (bmp != null) {
                thumbs[path] = bmp
                invalidate()
            }
        }
    }

    private fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        return String.format(Locale.US, "%.1f MB", kb / 1024.0)
    }

    override fun onGetTemplate(): Template {
        val st = PrinterSession.moonraker.state.value
        val isPrintingNow = st.printState == "printing" || st.printState == "paused"
        val dateFmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())

        val rows = files.map { item ->
            ensureThumb(item.path)
            val shortName = item.path.substringAfterLast("/")
            val dir = item.path.substringBeforeLast("/", "")
            val dateStr = if (item.modified > 0.0) dateFmt.format(Date((item.modified * 1000.0).toLong())) else ""
            val meta = buildString {
                append(formatSize(item.size))
                if (dateStr.isNotBlank()) append(" • $dateStr")
                if (dir.isNotBlank()) append(" • $dir")
            }

            val rowBuilder = Row.Builder()
                .setTitle(shortName)
                .addText(meta)
                .setBrowsable(true)
                .setOnClickListener {
                    if (isPrintingNow) {
                        CarToast.makeText(carContext, "Probíhá tisk, nejprve ho ukonči", CarToast.LENGTH_SHORT).show()
                    } else {
                        screenManager.push(
                            CarConfirmScreen(
                                carContext = carContext,
                                title = "Spustit tisk?",
                                message = "Spustit tisk souboru '$shortName'?",
                                confirmLabel = "Spustit tisk",
                                isDanger = false
                            ) {
                                PrinterSession.moonraker.startPrint(item.path)
                                CarToast.makeText(carContext, "Spouštím: $shortName", CarToast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }

            thumbs[item.path]?.let { bmp ->
                rowBuilder.setImage(CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build(), Row.IMAGE_TYPE_LARGE)
            }
            rowBuilder.build()
        }

        val listBuilder = ListTemplate.Builder()
            .setTitle("G-code soubory (${files.size})")
            .setHeaderAction(Action.BACK)
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(
                        Action.Builder()
                            .setTitle("Obnovit")
                            .setOnClickListener { loadFiles() }
                            .build()
                    )
                    .build()
            )

        if (isLoading && files.isEmpty()) {
            listBuilder.setLoading(true)
        } else {
            val emptyMsg = errorText ?: "Žádné G-code soubory"
            listBuilder.setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = emptyMsg,
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
        }

        return listBuilder.build()
    }
}
