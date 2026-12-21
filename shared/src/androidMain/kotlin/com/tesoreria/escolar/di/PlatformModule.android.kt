package com.tesoreria.escolar.di

import android.content.Context
import com.tesoreria.escolar.data.local.AndroidDatabaseDriverFactory
import com.tesoreria.escolar.data.local.DatabaseDriverFactory
import com.tesoreria.escolar.data.report.AndroidPdfReportExporter
import com.tesoreria.escolar.domain.repository.PdfReportExporter
import org.koin.dsl.module

fun androidPlatformModule(context: Context) = module {
    single<DatabaseDriverFactory> { AndroidDatabaseDriverFactory(context.applicationContext) }
    single<PdfReportExporter> { AndroidPdfReportExporter(context.applicationContext) }
}
