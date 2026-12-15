import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.1"
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)

    // Stejné síťové knihovny jako v Android verzi
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")

    // Stejné org.json API jako v Android SDK
    implementation("org.json:json:20240303")

    val osName = System.getProperty("os.name").lowercase()
    val osArch = System.getProperty("os.arch").lowercase()
    val isArm = osArch.contains("aarch64") || osArch.contains("arm")
    val webrtcClassifier = when {
        osName.contains("win") -> "windows-x86_64"
        osName.contains("mac") && isArm -> "macos-aarch64"
        osName.contains("mac") -> "macos-x86_64"
        isArm -> "linux-aarch64"
        else -> "linux-x86_64"
    }
    implementation("dev.onvoid.webrtc:webrtc-java:0.14.0")
    implementation("dev.onvoid.webrtc:webrtc-java:0.14.0:$webrtcClassifier")

    val jfxClassifier = when {
        osName.contains("win") -> "win"
        osName.contains("mac") && isArm -> "mac-aarch64"
        osName.contains("mac") -> "mac"
        isArm -> "linux-aarch64"
        else -> "linux"
    }
    val jfxVersion = "17.0.13"
    implementation("org.openjfx:javafx-base:$jfxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-graphics:$jfxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-controls:$jfxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-swing:$jfxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-media:$jfxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-web:$jfxVersion:$jfxClassifier")
}

compose.desktop {
    application {
        mainClass = "cz.klipper.klippercontrol.DesktopMainKt"
        javaHome = javaToolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(17))
        }.get().metadata.installationPath.asFile.absolutePath

        buildTypes.release.proguard {
            isEnabled.set(false)
        }

        nativeDistributions {
            targetFormats(
                TargetFormat.Msi,
                TargetFormat.Exe,
                TargetFormat.Dmg,
                TargetFormat.Deb
            )
            packageName = "KlipperControl"
            packageVersion = "1.3.0"
            description = "Klipper 3D Printer Control"
            vendor = "KlipperControl"

            modules(
                "java.base",
                "java.datatransfer",
                "java.desktop",
                "java.logging",
                "java.management",
                "java.naming",
                "java.net.http",
                "java.prefs",
                "java.scripting",
                "java.sql",
                "java.xml",
                "jdk.charsets",
                "jdk.crypto.ec",
                "jdk.jsobject",
                "jdk.localedata",
                "jdk.unsupported",
                "jdk.unsupported.desktop",
                "jdk.xml.dom"
            )

            windows {
                menuGroup = "KlipperControl"
                shortcut = true
                iconFile.set(project.file("src/main/resources/icon.ico"))
            }
            macOS {
                bundleID = "cz.klipper.klippercontrol"
                dockName = "KlipperControl"
                iconFile.set(project.file("src/main/resources/icon.icns"))
            }
            linux {
                packageName = "klippercontrol"
                menuGroup = "Utility"
                shortcut = true
                iconFile.set(project.file("src/main/resources/icon.png"))
            }
        }
    }
}