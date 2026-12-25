plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.pace.elite"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.pace.elite"
        minSdk = 33
        targetSdk = 36
        versionCode = 63
        versionName = "4.3.0"
        manifestPlaceholders["paceLabel"] = "Pace Elite"
    }
    buildTypes {
        getByName("debug") {
            if (providers.gradleProperty("paceParallel").orNull == "true") {
                applicationIdSuffix = ".preview"
                versionNameSuffix = "-preview"
                manifestPlaceholders["paceLabel"] = "Pace Elite 预览"
            }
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
    packaging {
        resources.excludes += setOf("META-INF/**", "licenses/**")
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    implementation(platform("androidx.compose:compose-bom-beta:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-material-android:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-squircle-android:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-icons-android:0.9.5-rc01")
}
