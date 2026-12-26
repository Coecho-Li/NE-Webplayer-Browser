plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.coecho.newebplayer"
    compileSdk = 36

    lint {
        checkReleaseBuilds = false
    }

    defaultConfig {
        applicationId = "com.coecho.newebplayer"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
}
