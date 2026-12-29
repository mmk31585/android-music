import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val apiBaseUrl: String = (project.findProperty("MUSE_API_BASE_URL") as? String)
    ?: "https://music-three-coral.vercel.app/api/v1/"
val webBaseUrl: String = (project.findProperty("MUSE_WEB_BASE_URL") as? String)
    ?.trim()
    ?.trimEnd('/')
    ?.takeIf { it.isNotBlank() }
    ?: "https://music-frontend-umber-delta.vercel.app"
val webHost: String = runCatching { URI(webBaseUrl).host }
    .getOrNull()
    ?.takeIf { it.isNotBlank() }
    ?: "music-frontend-umber-delta.vercel.app"
val googleWebClientId: String = (project.findProperty("MUSE_GOOGLE_WEB_CLIENT_ID") as? String)
    ?: "1002651523497-bmo9lj9in0jeoajq8e8el188lp5d9cmb.apps.googleusercontent.com"
val appVersionName: String = (project.findProperty("MUSE_VERSION_NAME") as? String)
    ?.takeIf { it.isNotBlank() } ?: "1.0.5"

fun versionCodeFor(versionName: String): Int {
    val match = Regex("""^(\d+)\.(\d+)\.(\d+)$""").matchEntire(versionName)
        ?: error("MUSE_VERSION_NAME must use the format major.minor.patch")
    val (major, minor, patch) = match.destructured
    val majorValue = major.toLong()
    val minorValue = minor.toLong()
    val patchValue = patch.toLong()
    require(majorValue <= 2_100) {
        "MUSE_VERSION_NAME major component exceeds Android's versionCode limit"
    }
    require(minorValue < 1_000 && patchValue < 1_000) {
        "MUSE_VERSION_NAME minor and patch components must be below 1000"
    }
    val code = majorValue * 1_000_000 + minorValue * 1_000 + patchValue
    require(code in 1..2_100_000_000) {
        "MUSE_VERSION_NAME produces an unsupported Android versionCode"
    }
    return code.toInt()
}

android {
    namespace = "ir.muse.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "ir.muse.app"
        minSdk = 24
        targetSdk = 35
        versionCode = versionCodeFor(appVersionName)
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
        buildConfigField("String", "WEB_BASE_URL", "\"$webBaseUrl\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        manifestPlaceholders["webHost"] = webHost
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
            buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val keystorePath = System.getenv("MUSE_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
                ?: System.getenv("ANDROID_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
            val keystorePassword = System.getenv("MUSE_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
                ?: System.getenv("ANDROID_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
            val keyAliasValue = System.getenv("MUSE_KEY_ALIAS")?.takeIf { it.isNotBlank() }
                ?: System.getenv("ANDROID_KEY_ALIAS")?.takeIf { it.isNotBlank() }
            val keyPasswordValue = System.getenv("MUSE_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
                ?: System.getenv("ANDROID_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
            signingConfig = if (
                !keystorePath.isNullOrBlank() &&
                file(keystorePath).exists() &&
                !keystorePassword.isNullOrBlank() &&
                !keyAliasValue.isNullOrBlank()
            ) {
                signingConfigs.create("release") {
                    storeFile = file(keystorePath)
                    storePassword = keystorePassword
                    keyAlias = keyAliasValue
                    keyPassword = keyPasswordValue ?: keystorePassword
                    enableV1Signing = true
                    enableV2Signing = true
                    enableV3Signing = true
                }
            } else {
                // Fall back to the debug signing config with V1/V2/V3 schemes enabled
                // so CI/release APKs install cleanly on all Android devices (7.0+).
                signingConfigs.getByName("debug").apply {
                    enableV1Signing = true
                    enableV2Signing = true
                    enableV3Signing = true
                }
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
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.google.identity.googleid)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.animation)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.ui)
    implementation(libs.media3.datasource.okhttp)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlinx.coroutines.test)
}
