package com.tesoreria.escolar.di

import com.tesoreria.escolar.data.local.DatabaseDriverFactory
import com.tesoreria.escolar.data.local.DesktopDatabaseDriverFactory
import com.tesoreria.escolar.data.report.DesktopPdfReportExporter
import com.tesoreria.escolar.domain.repository.PdfReportExporter
import org.koin.dsl.module

fun desktopPlatformModule() = module {
    single<DatabaseDriverFactory> { DesktopDatabaseDriverFactory() }
    single<PdfReportExporter> { DesktopPdfReportExporter() }
}
