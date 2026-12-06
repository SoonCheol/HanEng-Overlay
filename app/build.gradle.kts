plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "io.github.sooncheol.hanengoverlay"
    compileSdk = 35
    defaultConfig {
        applicationId = "io.github.sooncheol.hanengoverlay"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("HANENG_VERSION_CODE")?.toInt() ?: 2
        versionName = System.getenv("HANENG_VERSION_NAME") ?: "0.1.3"
    }
    buildFeatures { buildConfig = true }
    val signingPath = System.getenv("HANENG_KEYSTORE")
    if (!signingPath.isNullOrBlank()) {
        signingConfigs.create("distribution") {
            storeFile = file(signingPath)
            storeType = "PKCS12"
            storePassword = requireNotNull(System.getenv("HANENG_KEY_PASSWORD"))
            keyAlias = "haneng"
            keyPassword = storePassword
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("distribution")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core:1.15.0")
    testImplementation("junit:junit:4.13.2")
}
