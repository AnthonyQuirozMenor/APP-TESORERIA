package com.tesoreria.escolar.data.report

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.tesoreria.escolar.domain.calculator.MoneyFormatter
import com.tesoreria.escolar.domain.model.CardDetailSnapshot
import com.tesoreria.escolar.domain.model.TransactionType
import com.tesoreria.escolar.domain.repository.PdfReportExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.io.File
import java.io.FileOutputStream

class AndroidPdfReportExporter(private val context: Context) : PdfReportExporter {

    override suspend fun exportCardBalancePdf(snapshot: CardDetailSnapshot): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pdf = PdfDocument()
                val pageWidth = 595
                val pageHeight = 842
                val margin = 36f
                var pageNumber = 1
                var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                var canvas = page.canvas
                var y = 48f

                val titlePaint = Paint().apply {
                    color = Color.rgb(30, 58, 138)
                    textSize = 18f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val sectionPaint = Paint().apply {
                    color = Color.rgb(29, 78, 216)
                    textSize = 13f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val boldPaint = Paint().apply {
                    color = Color.BLACK
                    textSize = 10f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val bodyPaint = Paint().apply {
                    color = Color.DKGRAY
                    textSize = 10f
                }
                val linePaint = Paint().apply {
                    color = Color.LTGRAY
                    strokeWidth = 1f
                }

                fun ensureSpace(needed: Float) {
                    if (y + needed > pageHeight - 40f) {
                        pdf.finishPage(page)
                        pageNumber++
                        page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                        canvas = page.canvas
                        y = 48f
                    }
                }

                val nowDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
                val card = snapshot.card
                val balance = snapshot.balance

                // Header
                canvas.drawText("BALANCE DE TESORERÍA: ${card.title}", margin, y, titlePaint)
                y += 18f
                val subtitle = buildString {
                    append("Fecha de reporte: $nowDate  |  Frecuencia: ${card.frequency.label}")
                    if (!card.groupLabel.isNullOrBlank()) append("  |  Grupo: ${card.groupLabel}")
                }
                canvas.drawText(subtitle, margin, y, bodyPaint)
                y += 14f
                canvas.drawText(
                    "Cuota base: ${MoneyFormatter.formatSoles(card.unitAmountCents)} x ${card.totalPeriods} ${card.frequency.unitPlural}" +
                        if (card.multiplyByChildren) " (multiplica por hijos)" else " (cuota por familia)",
                    margin,
                    y,
                    bodyPaint
                )
                y += 12f
                canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                y += 20f

                // Financial summary
                canvas.drawText("1. RESUMEN FINANCIERO", margin, y, sectionPaint)
                y += 18f
                val summaryRows = listOf(
                    "Total esperado de padres (${balance.membersCount}):" to MoneyFormatter.formatSoles(balance.expectedTotalCents),
                    "Total recaudado de padres:" to MoneyFormatter.formatSoles(balance.collectedFromParentsCents),
                    "Otros ingresos:" to MoneyFormatter.formatSoles(balance.otherIncomeCents),
                    "Total egresos / gastos:" to MoneyFormatter.formatSoles(balance.expensesCents),
                    "SALDO ACTUAL EN CAJA:" to MoneyFormatter.formatSoles(balance.cashBalanceCents),
                    "Pendiente por cobrar:" to MoneyFormatter.formatSoles(balance.pendingToCollectCents)
                )
                summaryRows.forEachIndexed { idx, (label, amount) ->
                    val paint = if (idx == 4) boldPaint else bodyPaint
                    canvas.drawText(label, margin, y, paint)
                    canvas.drawText(amount, pageWidth - margin - 110f, y, paint)
                    y += 15f
                }
                y += 8f
                canvas.drawText(
                    "Estado de padres: ${balance.fullyPaidMembersCount} al día  |  ${balance.partialMembersCount} con abono parcial  |  ${balance.unpaidMembersCount} sin pagos",
                    margin,
                    y,
                    bodyPaint
                )
                y += 22f

                // Parents table
                ensureSpace(40f)
                canvas.drawText("2. DETALLE DE PADRES Y CUOTAS", margin, y, sectionPaint)
                y += 16f
                canvas.drawText("Padre / Madre", margin, y, boldPaint)
                canvas.drawText("Hijos", 220f, y, boldPaint)
                canvas.drawText("Avance", 265f, y, boldPaint)
                canvas.drawText("Pagado", 345f, y, boldPaint)
                canvas.drawText("Total", 425f, y, boldPaint)
                canvas.drawText("Falta", 500f, y, boldPaint)
                y += 6f
                canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                y += 14f

                if (snapshot.memberLedgers.isEmpty()) {
                    canvas.drawText("No hay padres registrados en esta tarjeta.", margin, y, bodyPaint)
                    y += 16f
                } else {
                    snapshot.memberLedgers.forEach { ledger ->
                        ensureSpace(18f)
                        val name = ledger.member.parentName.take(28)
                        canvas.drawText(name, margin, y, bodyPaint)
                        canvas.drawText("${ledger.member.childrenCount}", 228f, y, bodyPaint)
                        canvas.drawText("${ledger.completedPeriods}/${ledger.member.periodsCount}", 270f, y, bodyPaint)
                        canvas.drawText(MoneyFormatter.formatSoles(ledger.totalPaidCents), 345f, y, bodyPaint)
                        canvas.drawText(MoneyFormatter.formatSoles(ledger.member.totalExpectedCents), 425f, y, bodyPaint)
                        canvas.drawText(MoneyFormatter.formatSoles(ledger.remainingCents), 500f, y, bodyPaint)
                        y += 15f
                    }
                }

                y += 16f
                ensureSpace(40f)
                canvas.drawText("3. INGRESOS EXTRAS Y EGRESOS", margin, y, sectionPaint)
                y += 16f
                if (snapshot.transactions.isEmpty()) {
                    canvas.drawText("No se registraron ingresos extras ni egresos.", margin, y, bodyPaint)
                } else {
                    canvas.drawText("Fecha", margin, y, boldPaint)
                    canvas.drawText("Tipo", 115f, y, boldPaint)
                    canvas.drawText("Concepto", 185f, y, boldPaint)
                    canvas.drawText("Monto", 485f, y, boldPaint)
                    y += 6f
                    canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                    y += 14f

                    snapshot.transactions.forEach { tx ->
                        ensureSpace(18f)
                        val sign = if (tx.type == TransactionType.INCOME) "+" else "-"
                        canvas.drawText(tx.transactionDate.toString(), margin, y, bodyPaint)
                        canvas.drawText(tx.type.label, 115f, y, bodyPaint)
                        canvas.drawText(tx.concept.take(42), 185f, y, bodyPaint)
                        canvas.drawText("$sign${MoneyFormatter.formatSoles(tx.amountCents)}", 475f, y, bodyPaint)
                        y += 15f
                    }
                }

                pdf.finishPage(page)

                val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
                val safeName = card.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(30)
                val outFile = File(reportsDir, "Balance_${safeName}_$nowDate.pdf")
                FileOutputStream(outFile).use { pdf.writeTo(it) }
                pdf.close()

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Balance ${card.title} ($nowDate)")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, "Compartir o guardar balance PDF")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )

                outFile.absolutePath
            }
        }
}
