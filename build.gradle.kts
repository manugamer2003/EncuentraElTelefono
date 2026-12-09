// Archivo de compilación raíz: solo declara los plugins que usa el módulo :app.
plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 ya trae Kotlin integrado; declararlo aquí solo fija la versión de Kotlin.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
