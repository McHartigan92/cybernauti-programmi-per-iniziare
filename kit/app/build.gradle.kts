plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.kimera.craft"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kimera.craft"
        minSdk = 28
        targetSdk = 35
        versionCode = 11
        versionName = "0.11.0-demo"
    }

    // Se presente, usa la chiave in keystore/ (esclusa da git): così ogni APK si installa come aggiornamento.
    val fixedKey = rootProject.file("keystore/kimeracraft-debug.keystore")
    if (fixedKey.exists()) {
        signingConfigs {
            getByName("debug") {
                storeFile = fixedKey
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    } else {
        logger.warn(
            "\n⚠ CyberNautiKit: chiave di firma mancante (keystore/kimeracraft-debug.keystore).\n" +
                "  L'APK verrà firmato con un'altra chiave e NON si installerà come aggiornamento:\n" +
                "  crea una tua chiave e mettila in keystore/kimeracraft-debug.keystore (vedi README).\n",
        )
    }

    buildTypes {
        release {
            // APK ottimizzato: R8 toglie il codice e le risorse non usati
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // stessa chiave delle versioni precedenti: si installa come aggiornamento
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        // la libreria dell'IA del telefono è compilata con un Kotlin più recente: ne leggiamo comunque le classi
        freeCompilerArgs += "-Xskip-metadata-version-check"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "/META-INF/INDEX.LIST",
            "/META-INF/DEPENDENCIES",
            "/META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            "/META-INF/*.kotlin_module",
            // configurazioni per GraalVM e dati di crittografia post-quantistica: inutili su Android
            "/META-INF/native-image/**",
            "/org/bouncycastle/pqc/**",
        )
    }
}

// Nome del file APK: CyberNautiKit-<versione>.apk (es. CyberNautiKit-0.6.0.apk)
android.applicationVariants.all {
    val variant = this
    outputs.all {
        val suffix = if (variant.buildType.name == "debug") "-debug" else ""
        (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName =
            "CyberNautiKit-${variant.versionName}$suffix.apk"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Scanner documenti (bordi, raddrizzamento, filtri) tramite Google Play services
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")

    // Claude (facoltativo, solo online e solo su richiesta): SDK ufficiale Anthropic
    implementation("com.anthropic:anthropic-java:3.12.0")

    // OCR sul telefono (modello fornito dai servizi Google, l'APK non cresce)
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.2")
    // togli sfondo, offline (modello scaricato da Google Play)
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    // IA del telefono (Gemini Nano via AICore): offline, solo sui telefoni che la supportano
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta2")

    // Motore PDF (lettura/scrittura/modifica), porting Android di Apache PDFBox
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
