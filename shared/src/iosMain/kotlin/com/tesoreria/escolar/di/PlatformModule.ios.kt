package com.tesoreria.escolar.di

import com.tesoreria.escolar.data.local.DatabaseDriverFactory
import com.tesoreria.escolar.data.local.IosDatabaseDriverFactory
import com.tesoreria.escolar.data.report.IosPdfReportExporter
import com.tesoreria.escolar.domain.repository.PdfReportExporter
import org.koin.dsl.module

fun iosPlatformModule() = module {
    single<DatabaseDriverFactory> { IosDatabaseDriverFactory() }
    single<PdfReportExporter> { IosPdfReportExporter() }
}
