package com.tesoreria.escolar.data.local

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.tesoreria.escolar.db.TreasuryDatabase

class IosDatabaseDriverFactory : DatabaseDriverFactory {
    override fun createDriver(): SqlDriver =
        NativeSqliteDriver(TreasuryDatabase.Schema, "tesoreria_escolar.db")
}
