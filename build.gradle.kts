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
    implementation("io.ktor:ktor-server-core:3.6.3") {
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core-jvm")
    }
    implementation("io.ktor:ktor-server-cio:3.6.1") {
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core-jvm")
    }
    implementation("io.ktor:ktor-server-sse:3.6.1") {
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core-jvm")
    }
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-io-core:0.9.2")
    implementation("io.github.oshai:kotlin-logging:8.0.7")
    implementation("org.slf4j:slf4j-api:2.0.20")

    testImplementation("junit:junit:4.13.2")
    // IDE 2026.3 の JUnit 5 テストフレームワークは JUnit 6 API を要求するため 6.x を揃える。
    // 既存テストは JUnit 4 のため vintage エンジンで併走させる。
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    // IntelliJ Platform Gradle Plugin Dependencies Extension - read more:
    // https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-dependencies-extension.html
    intellijPlatform {
        intellijIdea("2026.3")
        // IDE 2026.3 で XML API が com.intellij.xml へ移動したため明示依存を追加する。
        // https://plugins.jetbrains.com/docs/intellij/api-changes-list-2026.html#20263
        bundledPlugin("com.intellij.xml")
        bundledPlugin("com.intellij.mcpServer")
        testFramework(TestFrameworkType.Platform)
        testFramework(TestFrameworkType.JUnit5)
        testBundledPlugins("com.intellij.modules.ultimate")
    }
}

tasks.test {
    useJUnitPlatform()
    // JUnit 5 の @TestApplication はアプリケーションを終了するため、JUnit 4 の BasePlatformTestCase と
    // 同一 JVM で混在させると後続テストが RejectedExecutionException で失敗する。クラス単位で分離する。
    forkEvery = 1
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "263"
            // 上限を設けない。243 以降の IntelliJ Platform は until-build を無視する。
            untilBuild = provider { null }
        }
    }

    signing {
        certificateChain = providers.environmentVariable("CERTIFICATE_CHAIN")
        privateKey = providers.environmentVariable("PRIVATE_KEY")
        password = providers.environmentVariable("PRIVATE_KEY_PASSWORD")
    }

    publishing {
        token = providers.environmentVariable("PUBLISH_TOKEN")
        host = "https://plugins.jetbrains.com"
        channels = listOf(providers.environmentVariable("PUBLISH_CHANNEL").getOrElse("default"))
    }
}
