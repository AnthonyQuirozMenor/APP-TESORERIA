package com.tesoreria.escolar.data.local

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.tesoreria.escolar.db.TreasuryDatabase

class AndroidDatabaseDriverFactory(private val context: Context) : DatabaseDriverFactory {
    override fun createDriver(): SqlDriver =
        AndroidSqliteDriver(TreasuryDatabase.Schema, context, "tesoreria_escolar.db")
}
