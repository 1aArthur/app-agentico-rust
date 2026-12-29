plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
// Shell Android que hospeda a cena Bevy 0.15 via GameActivity/winit
// (androidx.games:games-activity:2.0.2 — par suportado pelo Bevy v0.15.0,
// NAO a linha 4.x, que pertence ao android-activity mais novo).
// Packaging: SOMENTE a biblioteca Rust real (agent-3d cdylib, via
// `cargo ndk -t arm64-v8a build --release`, frente Nexus) entra no APK,
// copiada para src/main/jniLibs/arm64-v8a/. A bridge stub em cpp/
// (libagent_3d.so via CMake) foi REMOVIDA do build Gradle de proposito:
// mesmo nome da .so Rust = colisao no APK. Os arquivos cpp/ continuam
// no disco, apenas nao participam mais deste build.
android {
    namespace = "br.com.cue.agentico"
    compileSdk = 35
    // Pin explicito do NDK instalado no Sandbox (27.2.12479018); remover
    // ou trocar ao subir de versao para nao divergir do SDK local.
    ndkVersion = "27.2.12479018"
    defaultConfig {
        applicationId = "br.com.cue.agentico"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
        }
        debug {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    packaging {
        jniLibs {
            // .so vindas de src/main/jniLibs/arm64-v8a (cargo-ndk):
            // libagent_3d.so (Rust) e libc++_shared.so, se necessaria.
            useLegacyPackaging = false
        }
    }
}
dependencies {
    // Bevy 0.15.0 / winit: GameActivity hospeda a janela nativa e carrega
    // a .so Rust declarada em meta-data android.app.lib_name no Manifest
    // (frente Heart). Classe: com.google.androidgamesdk.GameActivity.
    implementation("androidx.games:games-activity:2.0.2")
    // GameActivity (2.0.2) estende AppCompatActivity: appcompat precisa
    // estar explicito no classpath para compilar a MainActivity.
    implementation("androidx.appcompat:appcompat:1.7.0")
}
