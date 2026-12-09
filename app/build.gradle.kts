import groovy.json.JsonSlurper

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/**
 * Salas por internet (Firebase). Si existe app/google-services.json (se descarga de la
 * consola de Firebase), se leen de ahí los datos del proyecto. Si no existe, la app
 * funciona igual pero solo por wifi.
 * Para probar con el emulador de Firebase: ./gradlew installDebug -PfirebaseEmulator=10.0.2.2
 */
data class FirebaseConfig(val projectId: String, val appId: String, val apiKey: String)

fun readFirebaseConfig(): FirebaseConfig? {
    val file = file("google-services.json")
    if (!file.exists()) return null
    @Suppress("UNCHECKED_CAST")
    val json = JsonSlurper().parse(file) as Map<String, Any?>
    val projectId = (json["project_info"] as Map<String, Any?>)["project_id"] as String
    val client = (json["client"] as List<Map<String, Any?>>).first { c ->
        val info = c["client_info"] as Map<String, Any?>
        (info["android_client_info"] as Map<String, Any?>)["package_name"] == "com.encuentraeltelefono"
    }
    val appId = (client["client_info"] as Map<String, Any?>)["mobilesdk_app_id"] as String
    val apiKey = ((client["api_key"] as List<Map<String, Any?>>).first())["current_key"] as String
    return FirebaseConfig(projectId, appId, apiKey)
}

val firebaseEmulator = (findProperty("firebaseEmulator") as String?).orEmpty()
val firebaseConfig = readFirebaseConfig()
    ?: if (firebaseEmulator.isNotEmpty()) FirebaseConfig("demo-encuentra", "1:1:android:1", "demo") else null

fun quoted(value: String?) = "\"" + (value ?: "") + "\""

android {
    namespace = "com.encuentraeltelefono"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.encuentraeltelefono"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "FIREBASE_PROJECT_ID", quoted(firebaseConfig?.projectId))
        buildConfigField("String", "FIREBASE_APP_ID", quoted(firebaseConfig?.appId))
        buildConfigField("String", "FIREBASE_API_KEY", quoted(firebaseConfig?.apiKey))
        buildConfigField("String", "FIREBASE_EMULATOR_HOST", quoted(firebaseEmulator))
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
