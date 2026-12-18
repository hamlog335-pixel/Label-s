plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.labels.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.labels.app"
        minSdk = 23
        targetSdk = 35
        // Keep the in-app version synchronized with the GitHub Actions build number.
        val buildNumber = (System.getenv("GITHUB_RUN_NUMBER")
            ?: file("../build-number.txt").takeIf { it.exists() }?.readText()?.trim()
            ?: "60").toInt()
        versionCode = buildNumber
        versionName = "0.$buildNumber"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}
    // CI uses one persistent private signing key so each APK can update the
    // previously installed app without uninstalling it or losing app data.
    val stableKeystorePath = System.getenv("LABELS_KEYSTORE_FILE")
    if (!stableKeystorePath.isNullOrBlank()) {
        android.signingConfigs.create("stable") {
            storeFile = file(stableKeystorePath)
            storePassword = System.getenv("LABELS_KEYSTORE_PASSWORD")
            keyAlias = "labelskey"
            keyPassword = System.getenv("LABELS_KEYSTORE_PASSWORD")
        }
        android.buildTypes.getByName("debug").signingConfig = android.signingConfigs.getByName("stable")
    }

dependencies {
    implementation(files("libs/BixolonLabelPrinterLibrary_V2.1.3.jar"))
    implementation(files("libs/libcommon_V1.4.6.jar"))
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("com.google.zxing:core:3.5.3")
}