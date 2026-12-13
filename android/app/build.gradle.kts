plugins { id("com.android.application") }
android {
    namespace = "app.nestkeep.inventory"
    compileSdk = 36
    defaultConfig { applicationId = "app.nestkeep.inventory"; minSdk = 26; targetSdk = 36; versionCode = 12; versionName = "0.6.2" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildTypes { release { isMinifyEnabled = false } }
}
dependencies { implementation("com.google.zxing:core:3.5.0"); testImplementation("junit:junit:4.13.2") }
