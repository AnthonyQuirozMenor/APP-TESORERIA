package com.tesoreria.escolar.data.report

import com.tesoreria.escolar.domain.model.CardDetailSnapshot
import com.tesoreria.escolar.domain.repository.PdfReportExporter

class IosPdfReportExporter : PdfReportExporter {
    override suspend fun exportCardBalancePdf(snapshot: CardDetailSnapshot): Result<String> =
        Result.failure(UnsupportedOperationException("La exportación PDF en iOS requiere compilación con Xcode."))
}
