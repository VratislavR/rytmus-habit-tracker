plugins {
    alias(libs.plugins.android.application) apply false
    // Compose plugin aj zarovná verziu vstavaného Kotlinu (AGP 9) na libs.versions.kotlin
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
