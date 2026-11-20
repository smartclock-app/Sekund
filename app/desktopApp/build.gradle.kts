import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":app:shared"))

    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "uk.dnpk.sekund.MainKt"

        nativeDistributions {
            // The app icon in each package format (the clock artwork from the old Tauri app): icons/ for
            // macOS and Windows, and Linux shares the window's PNG in src/main/resources.
            // .dmg for macOS, .msi for Windows, .deb for Linux and the Raspberry Pi. Each is built on its own
            // OS and CPU (jpackage can't cross-build): the arm64 .deb is built on an arm64 Linux machine.
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Sekund"
            packageVersion = providers.gradleProperty("sekund.version").get()
            description = "An always-on clock and dashboard"
            vendor = "Sekund"

            // The packages carry their own trimmed Java runtime with only these modules.
            // `./gradlew :app:desktopApp:suggestRuntimeModules` lists what the code uses directly; the rest are
            // loaded indirectly, so that task can't see them:
            // - jdk.crypto.ec: elliptic-curve crypto (update signatures, most HTTPS sites)
            // - java.naming: DNS lookups (mDNS, Ktor)
            // - jdk.localedata: month and day names for languages other than English
            modules(
                "java.instrument",
                "java.management",
                "jdk.security.auth",
                "jdk.unsupported",
                "jdk.crypto.ec",
                "java.naming",
                "jdk.localedata",
            )

            linux {
                // Installs to /opt/sekund, with the program at /opt/sekund/bin/Sekund (see docs/desktop.md).
                packageName = "sekund"
                // The package's Maintainer field ("Name <email>"). Set sekund.debMaintainer in
                // ~/.gradle/gradle.properties (or with -P) to put a contact address in the packages you build.
                debMaintainer = providers.gradleProperty("sekund.debMaintainer").getOrElse("Sekund")
                appCategory = "Utility"
                menuGroup = "Utility"
                shortcut = true
                iconFile.set(project.file("src/main/resources/sekund-icon.png")) // also the window icon
            }
            macOS {
                bundleID = "uk.dnpk.sekund"
                dockName = "Sekund"
                iconFile.set(project.file("icons/icon.icns"))
                // Opens sekund:// links (docs/deep-links.md); they arrive as "open URI" events (LinkHandoff).
                infoPlist {
                    extraKeysRawXml = """
                        <key>CFBundleURLTypes</key>
                        <array>
                            <dict>
                                <key>CFBundleURLName</key>
                                <string>uk.dnpk.sekund</string>
                                <key>CFBundleURLSchemes</key>
                                <array>
                                    <string>sekund</string>
                                </array>
                            </dict>
                        </array>
                    """.trimIndent()
                }
            }
            windows {
                menu = true
                shortcut = true
                // Lets a newer .msi replace an older one. Never change it.
                upgradeUuid = "8b0c6d0e-3f4a-4f61-9a55-6c1e2d7b9f13"
                iconFile.set(project.file("icons/icon.ico"))
            }
        }
    }
}

// The finished .deb is edited by two scripts, since jpackage can't be given our own .desktop file or files
// outside /opt/sekund. Only on Linux, where .debs are built.
// - add-deb-url-handler.sh: opens sekund:// links
// - add-deb-update-helper.sh: installs updates without a password (/opt/sekund/lib/install-update)
tasks.matching { task -> task.name == "packageDeb" || task.name == "packageReleaseDeb" }.configureEach {
    val scripts = listOf("add-deb-url-handler.sh", "add-deb-update-helper.sh").map { rootProject.file("scripts/$it") }
    val debFolder = layout.buildDirectory.dir(if (name == "packageDeb") "compose/binaries/main/deb" else "compose/binaries/main-release/deb")
    // Rebuild the package when the files the update helper adds change.
    inputs.files(scripts, rootProject.file("packaging/linux/install-update"), rootProject.file("packaging/linux/sekund-update.sudoers"))
    doLast {
        val debs = debFolder.get().asFile.listFiles { file -> file.name.endsWith(".deb") }.orEmpty()
        for (deb in debs) {
            for (script in scripts) {
                val process = ProcessBuilder(script.absolutePath, deb.absolutePath).inheritIO().start()
                check(process.waitFor() == 0) { "${script.name} failed for ${deb.name}" }
            }
        }
    }
}
