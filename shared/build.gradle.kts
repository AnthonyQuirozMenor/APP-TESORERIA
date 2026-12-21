import org.gradle.api.JavaVersion
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.sqldelight)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val supabaseUrl = localProps.getProperty("SUPABASE_URL")
    ?.takeIf { it.isNotBlank() }
    ?: System.getenv("SUPABASE_URL")?.takeIf { it.isNotBlank() }
    ?: "https://apgybrtubuqolmgkppkh.supabase.co"

val supabaseAnonKey = localProps.getProperty("SUPABASE_ANON_KEY")
    ?.takeIf { it.isNotBlank() }
    ?: System.getenv("SUPABASE_ANON_KEY")?.takeIf { it.isNotBlank() }
    ?: "sb_publishable_oPbPiS9C6z13cz4q_UK9jQ_4B1FQW23"

val generateSupabaseConfig by tasks.registering {
    val outputDir = layout.buildDirectory.dir("generated/supabase/commonMain/kotlin")
    outputs.dir(outputDir)
    inputs.property("supabaseUrl", supabaseUrl)
    inputs.property("supabaseAnonKey", supabaseAnonKey)
    doLast {
        val outFile = outputDir.get().file("com/tesoreria/escolar/data/remote/SupabaseBuildConfig.kt").asFile
        outFile.parentFile.mkdirs()
        val escapedUrl = supabaseUrl.replace("\"", "\\\"")
        val escapedKey = supabaseAnonKey.replace("\"", "\\\"")
        outFile.writeText(
            """
            package com.tesoreria.escolar.data.remote

            object SupabaseBuildConfig {
                const val SUPABASE_URL: String = "$escapedUrl"
                const val SUPABASE_ANON_KEY: String = "$escapedKey"
                val isConfigured: Boolean
                    get() = SUPABASE_URL.isNotBlank() && SUPABASE_ANON_KEY.isNotBlank()
            }
            """.trimIndent()
        )
    }
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        val commonMain by getting {
            kotlin.srcDir(generateSupabaseConfig)
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.ui)
                implementation(compose.components.resources)
                implementation(compose.materialIconsExtended)

                implementation(libs.androidx.lifecycle.viewmodelCompose)
                implementation(libs.androidx.lifecycle.runtimeCompose)

                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.datetime)
                implementation(libs.kotlinx.serialization.json)

                implementation(libs.koin.core)
                implementation(libs.koin.compose)
                implementation(libs.koin.compose.viewmodel)

                implementation(project.dependencies.platform(libs.supabase.bom))
                implementation(libs.supabase.auth)
                implementation(libs.supabase.postgrest)
                implementation(libs.ktor.client.core)

                implementation(libs.sqldelight.runtime)
                implementation(libs.sqldelight.coroutines)

                implementation(libs.settings)
                implementation(libs.settings.no.arg)
            }
        }

        val androidMain by getting {
            dependencies {
                implementation(libs.androidx.core.ktx)
                implementation(libs.androidx.activity.compose)
                implementation(libs.compose.uiToolingPreview)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.sqldelight.android)
            }
        }

        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.ktor.client.cio)
                implementation(libs.sqldelight.sqlite)
                implementation(libs.openpdf)
            }
        }

        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.sqldelight.native)
        }

        val commonTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

sqldelight {
    databases {
        create("TreasuryDatabase") {
            packageName.set("com.tesoreria.escolar.db")
        }
    }
}

android {
    namespace = "com.tesoreria.escolar.shared"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    debugImplementation(libs.compose.uiTooling)
}
