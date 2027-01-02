import java.time.Instant

plugins {
    kotlin("jvm")
    application
}

version = (findProperty("appVersion") as? String)?.trim()?.removePrefix("v")?.takeIf { it.isNotEmpty() }
    ?: System.getenv("APP_VERSION")?.trim()?.removePrefix("v")?.takeIf { it.isNotEmpty() }
    ?: "1.3.8"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

application {
    mainClass.set("cz.klipper.klippercontrol.web.WebServerMainKt")
}

val generatedBuildInfoDir = layout.buildDirectory.dir("generated/build-info")

val generateBuildInfo by tasks.registering {
    val outDir = generatedBuildInfoDir
    val appVer = project.version.toString()
    val rawBuild = (findProperty("appBuild") as? String)?.trim()
        ?: System.getenv("APP_BUILD")?.trim()
        ?: System.getenv("GITHUB_RUN_NUMBER")?.trim()
        ?: ""
    val rawCommit = (findProperty("appCommit") as? String)?.trim()
        ?: System.getenv("APP_COMMIT")?.trim()
        ?: System.getenv("GITHUB_SHA")?.trim()
        ?: runCatching {
            providers.exec {
                commandLine("git", "rev-parse", "--short", "HEAD")
                isIgnoreExitValue = true
            }.standardOutput.asText.get().trim()
        }.getOrDefault("")
    val shortCommit = rawCommit.take(7)
    inputs.property("version", appVer)
    inputs.property("build", rawBuild)
    inputs.property("commit", shortCommit)
    outputs.dir(outDir)
    doLast {
        val f = outDir.get().file("build-info.properties").asFile
        f.parentFile.mkdirs()
        val builtAt = Instant.now().toString()
        f.writeText(
            buildString {
                appendLine("name=KlipperControl Web")
                appendLine("version=$appVer")
                appendLine("build=$rawBuild")
                appendLine("commit=$shortCommit")
                appendLine("builtAt=$builtAt")
                appendLine("repoUrl=https://github.com/Veisen/KlipperControl")
                appendLine("license=GPL-3.0")
            }
        )
    }
}

sourceSets {
    main {
        resources.srcDir(generatedBuildInfoDir)
    }
}

tasks.named("processResources") {
    dependsOn(generateBuildInfo)
}

dependencies {
    val ktorVersion = "3.0.3"
    implementation("io.ktor:ktor-server-core:$ktorVersion")
    implementation("io.ktor:ktor-server-netty:$ktorVersion")
    implementation("io.ktor:ktor-server-websockets:$ktorVersion")
    implementation("io.ktor:ktor-server-cors:$ktorVersion")
    implementation("io.ktor:ktor-server-compression:$ktorVersion")

    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("org.json:json:20240303")
    implementation("org.slf4j:slf4j-simple:2.0.16")
    testImplementation("junit:junit:4.13.2")
}
