package com.tesoreria.escolar.data.report

import com.lowagie.text.Document
import com.lowagie.text.Element
import com.lowagie.text.Font
import com.lowagie.text.PageSize
import com.lowagie.text.Paragraph
import com.lowagie.text.Phrase
import com.lowagie.text.pdf.PdfPCell
import com.lowagie.text.pdf.PdfPTable
import com.lowagie.text.pdf.PdfWriter
import com.tesoreria.escolar.domain.calculator.MoneyFormatter
import com.tesoreria.escolar.domain.model.CardDetailSnapshot
import com.tesoreria.escolar.domain.model.TransactionType
import com.tesoreria.escolar.domain.repository.PdfReportExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.awt.Color
import java.awt.Desktop
import java.io.File
import java.io.FileOutputStream

class DesktopPdfReportExporter : PdfReportExporter {

    override suspend fun exportCardBalancePdf(snapshot: CardDetailSnapshot): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val nowDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
                val card = snapshot.card
                val balance = snapshot.balance

                val userHome = File(System.getProperty("user.home"))
                val docsDir = File(userHome, "Documents").takeIf { it.exists() } ?: userHome
                val reportsDir = File(docsDir, "TesoreriaEscolar").apply { mkdirs() }
                val safeName = card.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(30)
                val outFile = File(reportsDir, "Balance_${safeName}_$nowDate.pdf")

                val document = Document(PageSize.A4, 36f, 36f, 40f, 40f)
                FileOutputStream(outFile).use { fos ->
                    PdfWriter.getInstance(document, fos)
                    document.open()

                    val titleFont = Font(Font.HELVETICA, 17f, Font.BOLD, Color(30, 58, 138))
                    val sectionFont = Font(Font.HELVETICA, 12f, Font.BOLD, Color(29, 78, 216))
                    val headerFont = Font(Font.HELVETICA, 9.5f, Font.BOLD, Color.WHITE)
                    val boldFont = Font(Font.HELVETICA, 10f, Font.BOLD, Color.BLACK)
                    val bodyFont = Font(Font.HELVETICA, 9.5f, Font.NORMAL, Color(30, 41, 59))

                    document.add(Paragraph("BALANCE DE TESORERÍA: ${card.title}", titleFont))
                    val meta = buildString {
                        append("Fecha de reporte: $nowDate  |  Frecuencia: ${card.frequency.label}")
                        if (!card.groupLabel.isNullOrBlank()) append("  |  Grupo: ${card.groupLabel}")
                    }
                    document.add(Paragraph(meta, bodyFont))
                    document.add(
                        Paragraph(
                            "Cuota base: ${MoneyFormatter.formatSoles(card.unitAmountCents)} x ${card.totalPeriods} ${card.frequency.unitPlural}" +
                                if (card.multiplyByChildren) " (multiplica por hijos)" else " (cuota fija por familia)",
                            bodyFont
                        )
                    )
                    document.add(Paragraph(" "))

                    // 1. Resumen Financiero
                    document.add(Paragraph("1. RESUMEN FINANCIERO", sectionFont))
                    val summaryTable = PdfPTable(2).apply {
                        widthPercentage = 100f
                        setSpacingBefore(6f)
                        setSpacingAfter(10f)
                        setWidths(floatArrayOf(3f, 1.2f))
                    }
                    fun addSummaryRow(label: String, value: String, highlight: Boolean = false) {
                        val f = if (highlight) boldFont else bodyFont
                        val bg = if (highlight) Color(239, 246, 255) else Color.WHITE
                        summaryTable.addCell(PdfPCell(Phrase(label, f)).apply {
                            backgroundColor = bg
                            setPadding(6f)
                        })
                        summaryTable.addCell(PdfPCell(Phrase(value, f)).apply {
                            backgroundColor = bg
                            horizontalAlignment = Element.ALIGN_RIGHT
                            setPadding(6f)
                        })
                    }
                    addSummaryRow("Total esperado de padres (${balance.membersCount})", MoneyFormatter.formatSoles(balance.expectedTotalCents))
                    addSummaryRow("Total recaudado de padres", MoneyFormatter.formatSoles(balance.collectedFromParentsCents))
                    addSummaryRow("Otros ingresos", MoneyFormatter.formatSoles(balance.otherIncomeCents))
                    addSummaryRow("Total egresos / gastos", MoneyFormatter.formatSoles(balance.expensesCents))
                    addSummaryRow("SALDO ACTUAL EN CAJA", MoneyFormatter.formatSoles(balance.cashBalanceCents), highlight = true)
                    addSummaryRow("Pendiente por cobrar", MoneyFormatter.formatSoles(balance.pendingToCollectCents))
                    document.add(summaryTable)
                    document.add(
                        Paragraph(
                            "Estado de padres: ${balance.fullyPaidMembersCount} al día  |  ${balance.partialMembersCount} con abono parcial  |  ${balance.unpaidMembersCount} sin pagos",
                            bodyFont
                        )
                    )
                    document.add(Paragraph(" "))

                    // 2. Detalle de Padres
                    document.add(Paragraph("2. DETALLE DE PADRES Y CUOTAS", sectionFont))
                    val membersTable = PdfPTable(6).apply {
                        widthPercentage = 100f
                        setSpacingBefore(6f)
                        setSpacingAfter(12f)
                        setWidths(floatArrayOf(3.2f, 0.8f, 1.1f, 1.3f, 1.3f, 1.3f))
                    }
                    listOf("Padre / Madre", "Hijos", "Avance", "Pagado", "Total", "Falta").forEach { col ->
                        membersTable.addCell(PdfPCell(Phrase(col, headerFont)).apply {
                            backgroundColor = Color(30, 58, 138)
                            setPadding(6f)
                        })
                    }
                    if (snapshot.memberLedgers.isEmpty()) {
                        membersTable.addCell(PdfPCell(Phrase("No hay padres registrados.", bodyFont)).apply {
                            colspan = 6
                            setPadding(6f)
                        })
                    } else {
                        snapshot.memberLedgers.forEach { ledger ->
                            membersTable.addCell(PdfPCell(Phrase(ledger.member.parentName, bodyFont)).apply { setPadding(5f) })
                            membersTable.addCell(PdfPCell(Phrase("${ledger.member.childrenCount}", bodyFont)).apply {
                                horizontalAlignment = Element.ALIGN_CENTER
                                setPadding(5f)
                            })
                            membersTable.addCell(PdfPCell(Phrase("${ledger.completedPeriods}/${ledger.member.periodsCount}", bodyFont)).apply {
                                horizontalAlignment = Element.ALIGN_CENTER
                                setPadding(5f)
                            })
                            membersTable.addCell(PdfPCell(Phrase(MoneyFormatter.formatSoles(ledger.totalPaidCents), bodyFont)).apply {
                                horizontalAlignment = Element.ALIGN_RIGHT
                                setPadding(5f)
                            })
                            membersTable.addCell(PdfPCell(Phrase(MoneyFormatter.formatSoles(ledger.member.totalExpectedCents), bodyFont)).apply {
                                horizontalAlignment = Element.ALIGN_RIGHT
                                setPadding(5f)
                            })
                            membersTable.addCell(PdfPCell(Phrase(MoneyFormatter.formatSoles(ledger.remainingCents), bodyFont)).apply {
                                horizontalAlignment = Element.ALIGN_RIGHT
                                setPadding(5f)
                            })
                        }
                    }
                    document.add(membersTable)

                    // 3. Otros ingresos y egresos
                    document.add(Paragraph("3. INGRESOS EXTRAS Y EGRESOS", sectionFont))
                    val txTable = PdfPTable(4).apply {
                        widthPercentage = 100f
                        setSpacingBefore(6f)
                        setWidths(floatArrayOf(1.3f, 1.1f, 3.6f, 1.4f))
                    }
                    listOf("Fecha", "Tipo", "Concepto", "Monto").forEach { col ->
                        txTable.addCell(PdfPCell(Phrase(col, headerFont)).apply {
                            backgroundColor = Color(30, 58, 138)
                            setPadding(6f)
                        })
                    }
                    if (snapshot.transactions.isEmpty()) {
                        txTable.addCell(PdfPCell(Phrase("No se registraron movimientos adicionales.", bodyFont)).apply {
                            colspan = 4
                            setPadding(6f)
                        })
                    } else {
                        snapshot.transactions.forEach { tx ->
                            val sign = if (tx.type == TransactionType.INCOME) "+" else "-"
                            txTable.addCell(PdfPCell(Phrase(tx.transactionDate.toString(), bodyFont)).apply { setPadding(5f) })
                            txTable.addCell(PdfPCell(Phrase(tx.type.label, bodyFont)).apply { setPadding(5f) })
                            txTable.addCell(PdfPCell(Phrase(tx.concept, bodyFont)).apply { setPadding(5f) })
                            txTable.addCell(PdfPCell(Phrase("$sign${MoneyFormatter.formatSoles(tx.amountCents)}", bodyFont)).apply {
                                horizontalAlignment = Element.ALIGN_RIGHT
                                setPadding(5f)
                            })
                        }
                    }
                    document.add(txTable)
                    document.close()
                }

                runCatching {
                    if (Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().open(outFile)
                    }
                }

                outFile.absolutePath
            }
        }
}
