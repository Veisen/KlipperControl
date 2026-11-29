package cz.klipper.klippercontrol.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import cz.klipper.klippercontrol.PrintEnergyTracker
import cz.klipper.klippercontrol.PrintHistoryItem
import cz.klipper.klippercontrol.PrintHistoryTotals
import cz.klipper.klippercontrol.PrinterSession
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class CarHistoryScreen(carContext: CarContext) : Screen(carContext) {
    private var jobs: List<PrintHistoryItem> = emptyList()
    private var totals: PrintHistoryTotals? = null
    private var isLoading: Boolean = true
    private var errorText: String? = null
    private var page: Int = 0

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                loadHistory()
            }
        })
    }

    private fun loadHistory() {
        isLoading = true
        errorText = null
        invalidate()
        PrinterSession.moonraker.fetchPrintHistory(limit = 30) { list, t, err ->
            isLoading = false
            jobs = list
            totals = t
            errorText = err
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val energySettings = PrintEnergyTracker.loadSettings(carContext)
        val records = PrintEnergyTracker.loadRecords(carContext)
        val cal = Calendar.getInstance()
        val curYear = cal.get(Calendar.YEAR)
        val curMonth = cal.get(Calendar.MONTH)
        val monthKwh = records.filter { r ->
            if (r.endTimeSec <= 0L) return@filter false
            val c = Calendar.getInstance().apply { timeInMillis = r.endTimeSec * 1000L }
            c.get(Calendar.YEAR) == curYear && c.get(Calendar.MONTH) == curMonth
        }.sumOf { it.kwh }
        val monthCost = monthKwh * energySettings.pricePerKwh

        val dateFmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
        val rows = buildList {
            add(
                Row.Builder()
                    .setTitle(
                        String.format(
                            Locale.US,
                            "Tento měsíc: %.2f kWh (%.1f %s)",
                            monthKwh,
                            monthCost,
                            energySettings.currency
                        )
                    )
                    .addText(
                        totals?.let { t ->
                            String.format(
                                Locale.US,
                                "Celkem %d tisků • %s • %.1f m filamentu",
                                t.totalJobs,
                                CarPrinterHelper.formatDuration(t.totalPrintTimeSec),
                                t.totalFilamentMm / 1000.0
                            )
                        } ?: "Měřená spotřeba ze zásuvky"
                    )
                    .build()
            )

            jobs.forEach { job ->
                val shortName = job.filename.substringAfterLast("/").ifBlank { "Neznámý soubor" }
                val statusLabel = when (job.status.lowercase()) {
                    "completed" -> "Dokončeno"
                    "cancelled" -> "Zrušeno"
                    "error" -> "Chyba"
                    "in_progress" -> "Probíhá"
                    else -> job.status
                }
                val dateStr = if (job.endTimeSec > 0L) {
                    dateFmt.format(Date(job.endTimeSec * 1000L))
                } else if (job.startTimeSec > 0L) {
                    dateFmt.format(Date(job.startTimeSec * 1000L))
                } else {
                    ""
                }
                add(
                    Row.Builder()
                        .setTitle(shortName)
                        .addText("$statusLabel • ${CarPrinterHelper.formatDuration(job.printDurationSec)}${if (dateStr.isNotBlank()) " • $dateStr" else ""}")
                        .build()
                )
            }
        }

        val builder = ListTemplate.Builder()
            .setTitle("Historie & Spotřeba")
            .setHeaderAction(Action.BACK)
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(
                        Action.Builder()
                            .setTitle("Obnovit")
                            .setOnClickListener { loadHistory() }
                            .build()
                    )
                    .build()
            )

        if (isLoading && jobs.isEmpty()) {
            builder.setLoading(true)
        } else {
            builder.setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = errorText ?: "Historie tisku je prázdná",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
        }

        return builder.build()
    }
}
