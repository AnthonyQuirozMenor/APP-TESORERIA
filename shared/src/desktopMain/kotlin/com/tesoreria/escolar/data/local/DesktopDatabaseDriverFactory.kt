package com.tesoreria.escolar.data.local

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.tesoreria.escolar.db.TreasuryDatabase
import java.io.File

class DesktopDatabaseDriverFactory : DatabaseDriverFactory {
    override fun createDriver(): SqlDriver {
        val appDir = File(System.getProperty("user.home"), ".tesoreria-escolar").apply { mkdirs() }
        val dbFile = File(appDir, "tesoreria_escolar.db")
        val isNewDb = !dbFile.exists()
        val driver = JdbcSqliteDriver("jdbc:sqlite:${dbFile.absolutePath}")
        if (isNewDb) {
            TreasuryDatabase.Schema.create(driver)
        }
        return driver
    }
}
