plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/** Identifiant définitif de l'appli Winek sur Play (ne plus jamais le changer après la première publication). */
val APPLICATION_ID = "com.winek.app"

/**
 * Identifiants Firebase lus dans app/google-services.json (téléchargé depuis la console Firebase, ignoré par Git).
 * Fichier absent : chaînes vides, l'appli fonctionne sans notifications appli fermée.
 */
@Suppress("UNCHECKED_CAST")
val firebase: Map<String, String> = run {
    // Lu via providers pour que le cache de configuration relise le fichier quand il apparaît ou change.
    val text = providers.fileContents(layout.projectDirectory.file("google-services.json")).asText.orNull
        ?: return@run emptyMap()
    val root = groovy.json.JsonSlurper().parseText(text) as Map<String, Any?>
    val project = root["project_info"] as? Map<String, Any?> ?: emptyMap()
    val clients = root["client"] as? List<Map<String, Any?>> ?: emptyList()
    val client = clients.firstOrNull {
        ((it["client_info"] as? Map<*, *>)?.get("android_client_info") as? Map<*, *>)?.get("package_name") == APPLICATION_ID
    } ?: return@run emptyMap()
    mapOf(
        "FCM_APP_ID" to ((client["client_info"] as Map<*, *>)["mobilesdk_app_id"] as? String).orEmpty(),
        "FCM_API_KEY" to (((client["api_key"] as? List<*>)?.firstOrNull() as? Map<*, *>)?.get("current_key") as? String).orEmpty(),
        "FCM_PROJECT_ID" to (project["project_id"] as? String).orEmpty(),
        "FCM_SENDER_ID" to (project["project_number"] as? String).orEmpty(),
        // Client OAuth « Web » (type 3) créé en activant Google dans Firebase Authentication : audience du jeton Google.
        "GOOGLE_WEB_CLIENT_ID" to ((client["oauth_client"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
            .firstOrNull { (it["client_type"] as? Number)?.toInt() == 3 }?.get("client_id") as? String).orEmpty(),
    )
}

android {
    namespace = "com.example.mymatchapp"
    compileSdk {
        version = release(37) {
            minorApiLevel = 0
        }
    }

    defaultConfig {
        applicationId = APPLICATION_ID
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "com.example.mymatchapp.WinekTestRunner"
        for (key in listOf("FCM_APP_ID", "FCM_API_KEY", "FCM_PROJECT_ID", "FCM_SENDER_ID", "GOOGLE_WEB_CLIENT_ID"))
            buildConfigField("String", key, "\"${firebase[key].orEmpty()}\"")
    }

    buildTypes {
        debug {
            // Backend Spring local vu depuis l'émulateur (10.0.2.2 = localhost de la machine hôte).
            // Port 8081 car 8080 est pris par Jenkins ; surchargeable avec -Pmatcho.apiUrl=...
            val apiUrl = providers.gradleProperty("matcho.apiUrl").getOrElse("http://10.0.2.2:8081")
            buildConfigField("String", "API_BASE_URL", "\"$apiUrl\"")
        }
        release {
            // À remplacer par l'URL HTTPS du serveur de production.
            buildConfigField("String", "API_BASE_URL", "\"https://api.matcho.example\"")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    androidResources { noCompress += "tflite" }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.okhttp)
    implementation(libs.okhttpSse)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.stream.webrtc)
    implementation(libs.mlkit.face)
    implementation(libs.litert)
    implementation(libs.filament) { exclude(group = "org.jetbrains.kotlin") }
    implementation(libs.firebase.messaging)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.google.id)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
