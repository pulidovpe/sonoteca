plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Versión de la app: la única fuente es src/sonoteca/__init__.py (la misma del escritorio). `providers.fileContents` hace que Gradle
// vuelva a configurar cuando ese archivo cambia (si no, la caché de configuración se quedaría con la versión vieja).
// versionName = «1.0.30» y versionCode = mayor*10000 + menor*100 + parche (1.0.30 -> 10030). Sin el archivo (p. ej. se abre solo android/):
// 0.0.0 y versionCode 1, para que el proyecto siga compilando.
val appVersion: List<Int> = providers.fileContents(rootProject.layout.projectDirectory.file("../src/sonoteca/__init__.py")).asText
    .orElse("")
    .map { text ->
        Regex("__version__\\s*=\\s*\"(\\d+)\\.(\\d+)\\.(\\d+)\"").find(text)?.groupValues?.drop(1)?.map { it.toInt() }
            ?: listOf(0, 0, 0)
    }
    .get()

// Firma de la release: SOLO si el entorno trae las cuatro variables (el trabajo de release de la CI). Sin ellas, `assembleRelease` sigue
// compilando sin firmar, como hasta ahora (builds locales). La clave y las contraseñas NUNCA van en el repositorio.
val releaseStorePath: String? = providers.environmentVariable("ANDROID_KEYSTORE_PATH").orNull
val releaseStorePassword: String? = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias: String? = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val releaseKeyPassword: String? = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val canSignRelease = listOf(releaseStorePath, releaseStorePassword, releaseKeyAlias, releaseKeyPassword).all { !it.isNullOrBlank() }

android {
    namespace = "io.github.pulidovpe.sonoteca"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "io.github.pulidovpe.sonoteca"
        minSdk = 29
        targetSdk = 37
        versionCode = (appVersion[0] * 10000 + appVersion[1] * 100 + appVersion[2]).coerceAtLeast(1)
        versionName = appVersion.joinToString(".")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (canSignRelease) {
            create("release") {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            if (canSignRelease) signingConfig = signingConfigs.getByName("release")
            // R8 DESACTIVADO en la release. Con `optimization { enable = true; packageScope = … }` la app se cerraba nada más abrirla:
            // `IllegalAccessError: Class kotlin.collections.g extended by class sq is inaccessible` al inicializar androidx.startup (R8 renombra
            // clases de androidx/kotlin a paquetes distintos y rompe el acceso entre ellas). El APK pesa más, pero arranca. Volver a activarlo
            // exige probarlo en el teléfono cambio a cambio (reglas de conservación), no solo compilarlo.
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

// Esquemas de Room (versionados en git: base para las migraciones futuras)
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    // En las pruebas JVM, org.json de android.jar es un esqueleto que falla: se usa la biblioteca real
    testImplementation(libs.org.json)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
