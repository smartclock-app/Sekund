// :app:shared: the root UI that both the Android and Desktop apps show (shell, menus, settings
// screens), plus BuiltInPlugins.kt: the list of plugins compiled into the app.
plugins {
    id("sekund.compose-library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":app:runtime"))

            // Built-in plugins. Each one is also listed in BuiltInPlugins.kt.
            implementation(project(":plugins:clock"))
            implementation(project(":plugins:calendar"))
            implementation(project(":plugins:google"))
            implementation(project(":plugins:trakt"))
            implementation(project(":plugins:slideshow"))
            implementation(project(":plugins:alexa"))
            implementation(project(":plugins:homeassistant"))
            implementation(project(":plugins:declarative")) // the engine for JSON-defined widgets
            api(project(":plugins:declarative-builtins")) // the JSON widgets shipped with the app (read by the entry points)

            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
        }
        androidMain.dependencies {
            implementation(libs.compose.uiTooling)
        }
        // Compose UI tests (runComposeUiTest) run on the desktop JVM: no emulator needed.
        jvmTest.dependencies {
            implementation(libs.compose.uiTest)
            // Skia's native library for this computer, which the tests draw with.
            implementation(compose.desktop.currentOs)
            implementation(project(":app:sdk-testing"))
        }
    }
}
