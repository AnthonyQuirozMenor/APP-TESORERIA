import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    sourceSets {
        val desktopMain by getting {
            dependencies {
                implementation(projects.shared)
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.koin.core)
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.tesoreria.escolar.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "TesoreriaEscolar"
            packageVersion = "1.0.0"
            description = "Control de cuotas, pagos y balances escolares"
            vendor = "Tesoreria Escolar"
            includeAllModules = true

            windows {
                menuGroup = "Tesoreria Escolar"
                shortcut = true
                upgradeUuid = "8d62b21c-78a4-4e52-9b19-28c14970f612"
            }
        }
    }
}
