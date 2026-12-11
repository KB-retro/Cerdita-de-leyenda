plugins { id("com.android.application") }

android {
    namespace = "es.kbretro.cerdita"
    compileSdk = 35
    ndkVersion = "27.3.13750724"
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "es.kbretro.cerdita"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += listOf("arm64-v8a") }
        externalNativeBuild { cmake { arguments += listOf("-DANDROID_STL=c++_static") } }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }
    // Clases Java de SDL2 directamente desde third_party/SDL (tools/fetch_deps.sh)
    sourceSets["main"].java.srcDir("../../third_party/SDL/android-project/app/src/main/java")
    // zelda3_assets.dat (generado desde TU ROM por tools/make_assets.sh) va en src/main/assets: no se versiona
    androidResources { noCompress += listOf("dat", "opuz", "pcm") }

    // Firma: tu clave con CERDITA_KEYSTORE (+ _PASSWORD, CERDITA_KEY_ALIAS, CERDITA_KEY_PASSWORD);
    // si no, la clave de depuración del SDK (vale para instalar a mano, pero no para actualizar
    // encima de un APK firmado con la otra).
    val ks = System.getenv("CERDITA_KEYSTORE")
    signingConfigs {
        if (ks != null) create("own") {
            storeFile = file(ks)
            storePassword = System.getenv("CERDITA_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("CERDITA_KEY_ALIAS") ?: "cerdita"
            keyPassword = System.getenv("CERDITA_KEY_PASSWORD") ?: System.getenv("CERDITA_KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (ks != null) "own" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
