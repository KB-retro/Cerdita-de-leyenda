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
        versionCode = 121
        versionName = "1.0.21"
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
    // zelda3_assets.dat (generado desde TU ROM por tools/make_assets.sh) va en src/main/assets: no se versiona.
    // zelda3.ini y shaders/ de Zelda3 HD (sin datos del juego) se copian de third_party en cada compilación.
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/zelda3hd"))
    // Icono hecho con TU imagen (tools/preparar_arte.py, no se versiona); si no hay, el de por defecto
    val arteRes = file("../../work/arte/res")
    val hayIcono = file("../../work/arte/res/mipmap-anydpi-v26/icono_juego.xml").isFile
    if (hayIcono) sourceSets["main"].res.srcDir(arteRes)
    defaultConfig.manifestPlaceholders["icono"] = if (hayIcono) "@mipmap/icono_juego" else "@mipmap/ic_launcher"
    androidResources { noCompress += listOf("dat", "opuz", "pcm", "ogg", "flac") }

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

// zelda3.ini (plantilla) y shaders/ de third_party/zelda3 → assets/zelda3/
val copiarZelda3Hd by tasks.registering(Sync::class) {
    from("../../third_party/zelda3") {
        include("zelda3.ini", "shaders/**")
        exclude("shaders/crt-mit/**")  // el CRT MIT no va en el APK (se veía feo)
    }
    // shaders propios (MIT): líneas de escaneo y escalado nítido
    from("../../shaders") {
        into("shaders")
    }
    into(layout.buildDirectory.dir("generated/zelda3hd/zelda3"))
}
tasks.named("preBuild") { dependsOn(copiarZelda3Hd) }
