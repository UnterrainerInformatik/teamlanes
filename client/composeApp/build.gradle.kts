import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("composeApp")
        browser {
            // Dev server port and the proxy to the backend live in webpack.config.d/devServer.js
            commonWebpackConfig {
                outputFileName = "composeApp.js"
            }
            // Unit tests run in headless Chrome (Karma); see karma.config.d for the software renderer
            testTask { useKarma { useChromeHeadless() } }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
        }
        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
            implementation(libs.kotlinx.browser)
        }
    }
}

// The monospace font for code in card texts (composeResources/font); the wasm canvas has no system fonts
compose.resources {
    packageOfResClass = "at.elitezettl.kanban.client.resources"
}

/**
 * Fails when a UI text is written inline instead of in the `Strings` objects (one per language): a string literal
 * with a German umlaut or ß, or a literal word handed to `Text(`, `label =`, `contentDescription =`,
 * `stateDescription =` or `onClickLabel =`. Comments are skipped.
 */
val checkUiStrings by tasks.registering {
    group = "verification"
    description = "Fails on UI texts outside the Strings objects."
    val sources = fileTree("src") {
        include("commonMain/**/*.kt", "wasmJsMain/**/*.kt")
        exclude("**/Strings*.kt", "**/DateTexts.kt", "**/Language.kt")
    }
    inputs.files(sources)
    val base = projectDir
    doLast {
        val literal = Regex("\"(?:[^\"\\\\]|\\\\.)*\"")
        val german = Regex("[äöüÄÖÜß]")
        val uiCall = Regex("""(?:\bText\(|\b(?:label|contentDescription|stateDescription|onClickLabel)\s*=\s*)"[^"$]*\p{L}""")
        val findings = sources.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                val code = line.trim()
                if (code.startsWith("//") || code.startsWith("*") || code.startsWith("/*")) return@mapIndexedNotNull null
                val withoutComment = line.substringBefore(" // ")
                val inline = literal.findAll(withoutComment).any { german.containsMatchIn(it.value) } ||
                    uiCall.containsMatchIn(withoutComment)
                if (inline) "${file.relativeTo(base)}:${index + 1}: $code" else null
            }
        }
        if (findings.isNotEmpty()) {
            throw GradleException("UI texts belong into the Strings objects:\n" + findings.joinToString("\n"))
        }
    }
}

tasks.named("check") { dependsOn(checkUiStrings) }
