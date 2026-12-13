import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

val releasePropsFile = rootProject.file("release.properties")
val releaseProps = Properties().apply {
    if (releasePropsFile.exists()) {
        releasePropsFile.inputStream().use { load(it) }
    }
}

fun resolveConfig(propName: String, envName: String, defaultValue: String = ""): String {
    val fromReleaseProps = releaseProps.getProperty(propName)
    val fromProp = project.findProperty(propName)?.toString()
    val fromEnv = System.getenv(envName)
    return listOf(fromReleaseProps, fromProp, fromEnv).firstOrNull { !it.isNullOrBlank() } ?: defaultValue
}

val prodApiUrl = resolveConfig("SMARTPDF_PROD_API_URL", "SMARTPDF_PROD_API_URL", "https://api.example.invalid/")
val prodHmacSecret = resolveConfig("SMARTPDF_PROD_HMAC_SECRET", "SMARTPDF_PROD_HMAC_SECRET", "")
val prodAdmobAppId = resolveConfig("ADMOB_PROD_APP_ID", "ADMOB_PROD_APP_ID", "")
val prodAdmobBanner = resolveConfig("ADMOB_PROD_BANNER_ID", "ADMOB_PROD_BANNER_ID", "")
val prodAdmobInterstitial = resolveConfig("ADMOB_PROD_INTERSTITIAL_ID", "ADMOB_PROD_INTERSTITIAL_ID", "")
val prodAdmobRewarded = resolveConfig("ADMOB_PROD_REWARDED_ID", "ADMOB_PROD_REWARDED_ID", "")

val prodAdsConfigured = prodAdmobAppId.isNotBlank() &&
    prodAdmobBanner.isNotBlank() &&
    prodAdmobInterstitial.isNotBlank()

val prodBillingConfigured = prodApiUrl.isNotBlank() &&
    !prodApiUrl.contains("api.example.invalid") &&
    prodHmacSecret.isNotBlank()

android {
    namespace = "com.satiiish.smartpdf"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.satiiish.smartpdf"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val storePath = keystoreProps.getProperty("storeFile") ?: System.getenv("KEYSTORE_PATH")
            if (!storePath.isNullOrBlank() && file(storePath).exists()) {
                storeFile = file(storePath)
                storePassword = keystoreProps.getProperty("storePassword") ?: System.getenv("KEYSTORE_PASSWORD")
                keyAlias = keystoreProps.getProperty("keyAlias") ?: System.getenv("KEY_ALIAS")
                keyPassword = keystoreProps.getProperty("keyPassword") ?: System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            val devApiUrl = resolveConfig("SMARTPDF_DEV_API_URL", "SMARTPDF_DEV_API_URL", "http://10.0.2.2:8080/")
            val devHmacSecret = resolveConfig("SMARTPDF_DEV_HMAC_SECRET", "SMARTPDF_DEV_HMAC_SECRET", "local-dev-change-me-in-prod")
            buildConfigField("String", "API_BASE_URL", "\"$devApiUrl\"")
            buildConfigField("String", "CLIENT_HMAC_SECRET", "\"$devHmacSecret\"")
            buildConfigField("boolean", "ADS_CONFIGURED", "true")
            buildConfigField("boolean", "BILLING_ENABLED", "true")
            // Google Mobile Ads official test unit IDs for debug builds only
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/6300978111\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val releaseConfig = signingConfigs.getByName("release")
            if (releaseConfig.storeFile != null) {
                signingConfig = releaseConfig
            }
            buildConfigField("String", "API_BASE_URL", "\"$prodApiUrl\"")
            buildConfigField("String", "CLIENT_HMAC_SECRET", "\"$prodHmacSecret\"")
            buildConfigField("boolean", "ADS_CONFIGURED", prodAdsConfigured.toString())
            buildConfigField("boolean", "BILLING_ENABLED", prodBillingConfigured.toString())
            buildConfigField("String", "ADMOB_BANNER_ID", "\"$prodAdmobBanner\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"$prodAdmobInterstitial\"")
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"$prodAdmobRewarded\"")
            // Placeholder Google Sample App ID only when prod ID isn't supplied yet; ads remain disabled via ADS_CONFIGURED=false
            manifestPlaceholders["admobAppId"] = prodAdmobAppId.ifBlank { "ca-app-pub-3940256099942544~3347511713" }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:ui"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":core:network"))
    implementation(project(":core:security"))
    implementation(project(":core:filemanager"))

    implementation(project(":domain:model"))
    implementation(project(":domain:repository"))
    implementation(project(":domain:usecase"))
    implementation(project(":domain:entitlement"))

    implementation(project(":data:mapper"))
    implementation(project(":data:local"))
    implementation(project(":data:remote"))
    implementation(project(":data:repository"))

    implementation(project(":pdfengine:validation"))
    implementation(project(":pdfengine:viewer"))
    implementation(project(":pdfengine:manipulation"))
    implementation(project(":pdfengine:annotation"))
    implementation(project(":pdfengine:security"))

    implementation(project(":monetization:consent"))
    implementation(project(":monetization:ads"))
    implementation(project(":monetization:billing"))

    implementation(project(":feature:home"))
    implementation(project(":feature:viewer"))
    implementation(project(":feature:merge"))
    implementation(project(":feature:split"))
    implementation(project(":feature:compress"))
    implementation(project(":feature:scanner"))
    implementation(project(":feature:ocr"))
    implementation(project(":feature:editor"))
    implementation(project(":feature:security"))
    implementation(project(":feature:subscription"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:history"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.pdfbox.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.hilt.compiler)

    testImplementation(project(":core:testing"))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
