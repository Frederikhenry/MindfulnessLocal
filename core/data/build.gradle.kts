plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "bo.com.fdx.mindfulnesslocal.data"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("androidTest").assets.srcDir("../database/schemas")
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core:backup"))
    implementation(project(":core:domain"))
    implementation(project(":core:database"))
    implementation(project(":core:legacyimport"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.room.runtime)

    testImplementation(kotlin("test"))

    androidTestImplementation(project(":core:testing"))
    androidTestImplementation(libs.kotlinx.serialization.json)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
