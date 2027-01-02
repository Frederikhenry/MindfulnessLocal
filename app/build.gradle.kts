import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

fun loadRootPropertiesViaProvider(fileName: String): Properties = Properties().apply {
    val text = providers
        .fileContents(rootProject.layout.projectDirectory.file(fileName))
        .asText
        .orNull
        ?.removePrefix("\uFEFF")
    if (!text.isNullOrBlank()) {
        load(text.reader())
    }
}

val localProps = loadRootPropertiesViaProvider("local.properties")
val keystoreProps = loadRootPropertiesViaProvider("keystore.properties")

fun readSyncConfigProperty(key: String): String {
    val raw = localProps.getProperty(key) ?: providers.environmentVariable(key).orNull ?: ""
    return raw.trim().replace("\\", "\\\\").replace("\"", "\\\"")
}

fun readReleaseProp(key: String): String? =
    (providers.gradleProperty(key).orNull
        ?: keystoreProps.getProperty(key)
        ?: providers.environmentVariable(key).orNull)
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

val resolvedVersionCode = readReleaseProp("ANCLA_VERSION_CODE")?.toIntOrNull()?.coerceAtLeast(1) ?: 4
val resolvedVersionName = readReleaseProp("ANCLA_VERSION_NAME") ?: "0.3.0"

android {
    namespace = "bo.com.fdx.mindfulnesslocal"
    compileSdk = 36

    defaultConfig {
        applicationId = "bo.com.fdx.mindfulnesslocal"
        minSdk = 26
        targetSdk = 36
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SUPABASE_URL", "\"${readSyncConfigProperty("SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"${readSyncConfigProperty("SUPABASE_PUBLISHABLE_KEY")}\"")
    }

    val releaseStorePath = readReleaseProp("ANCLA_KEYSTORE_PATH")
    val releaseStoreFile = releaseStorePath?.let { rootProject.file(it) }?.takeIf { it.isFile }
    val releaseStorePassword = readReleaseProp("ANCLA_KEYSTORE_PASSWORD")
    val releaseKeyAlias = readReleaseProp("ANCLA_KEY_ALIAS")
    val releaseKeyPassword = readReleaseProp("ANCLA_KEY_PASSWORD")

    signingConfigs {
        if (releaseStoreFile != null &&
            releaseStorePassword != null &&
            releaseKeyAlias != null &&
            releaseKeyPassword != null
        ) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfigs.findByName("release")?.let { releaseSigning ->
                signingConfig = releaseSigning
            }
        }
        create("continuityTest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".continuitytest"
            versionNameSuffix = "-continuity-test"
            isDebuggable = true
            matchingFallbacks += listOf("debug")
        }
        create("dev") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            isDebuggable = true
            matchingFallbacks += listOf("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core:backup"))
    implementation(project(":core:model"))
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:database"))
    implementation(project(":core:legacyimport"))
    implementation(project(":core:sync"))
    implementation(libs.androidx.room.runtime)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(project(":core:testing"))

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(libs.androidx.room.runtime)
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(kotlin("test"))
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(project(":core:testing"))
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
