import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.intellij.platform")
    id("org.jetbrains.changelog")
    id("com.ncorti.ktfmt.gradle")
}

ktfmt { kotlinLangStyle() }

dependencies {
    // Ktor/SDK が推移的に持ち込む上流 coroutines を除外し、IDE バンドル版のみを使用する。
    // 全 configuration からの除外は Kotlin コンパイラが必要とする coroutines も消すため、対象依存に限定する。
    // https://github.com/JetBrains/intellij-platform-gradle-plugin/issues/1807
    implementation("io.modelcontextprotocol:kotlin-sdk-server:0.16.0") {
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core-jvm")
    }
    implementation("io.ktor:ktor-server-core:3.6.1") {
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core-jvm")
    }
    implementation("io.ktor:ktor-server-cio:3.6.1") {
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core-jvm")
    }
    implementation("io.ktor:ktor-server-sse:3.6.2") {
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core-jvm")
    }
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-io-core:0.9.2")
    implementation("io.github.oshai:kotlin-logging:8.0.7")
    implementation("org.slf4j:slf4j-api:2.0.20")

    testImplementation("junit:junit:4.13.2")

    // IntelliJ Platform Gradle Plugin Dependencies Extension - read more:
    // https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-dependencies-extension.html
    intellijPlatform {
        intellijIdea("2026.3")
        // IDE 2026.3 で XML API が com.intellij.xml へ移動したため明示依存を追加する。
        // https://plugins.jetbrains.com/docs/intellij/api-changes-list-2026.html#20263
        bundledPlugin("com.intellij.xml")
        testFramework(TestFrameworkType.Platform)
        testBundledPlugins("com.intellij.modules.ultimate")
    }
}
