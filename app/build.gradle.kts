import java.util.Properties
import java.io.File
import java.io.FileInputStream

plugins {
    alias(libs.plugins.android.application)
}

// Signing credentials live OUTSIDE the project tree (never committed).
// Resolution order per key: external properties file -> environment variable -> Gradle property.
// Point SPARK_SIGNING_PROPS (or -PsparkSigningProps) at the external properties file.
val signingPropsPath = System.getenv("SPARK_SIGNING_PROPS")
    ?: project.findProperty("sparkSigningProps") as String?
val signingPropsFile = signingPropsPath?.takeIf { it.isNotBlank() }?.let { file(it) }

val keystoreProps = Properties().apply {
    if (signingPropsFile?.exists() == true) {
        FileInputStream(signingPropsFile).use { load(it) }
    }
}

fun signingValue(key: String, envName: String): String? =
    (keystoreProps.getProperty(key)
        ?: System.getenv(envName)
        ?: project.findProperty(key) as String?)
        ?.takeIf { it.isNotBlank() }

// Relative paths in signing.properties are resolved relative to that file so the
// signing directory can be moved between devices without editing the file.
fun signingFile(value: String?): File? {
    if (value.isNullOrBlank()) return null
    val candidate = file(value)
    return if (candidate.isAbsolute) candidate
    else signingPropsFile?.absoluteFile?.parentFile?.resolve(value)
}

val storeFileResolved = signingFile(signingValue("storeFile", "SPARK_STORE_FILE"))
val storePass = signingValue("storePassword", "SPARK_STORE_PASSWORD")
val keyAliasValue = signingValue("keyAlias", "SPARK_KEY_ALIAS")
val keyPass = signingValue("keyPassword", "SPARK_KEY_PASSWORD")

// This project starts at minSdk 28 and has no legacy release signed by an older
// key, so the release is signed only with the current key (no key rotation /
// previous-key lineage). This keeps the APK signer unambiguous in every tool.
val hasValidSigningProps =
    listOf(storeFileResolved, storePass, keyAliasValue, keyPass).all { it != null } &&
        storeFileResolved!!.exists()

android {
    namespace = "com.coecho.newebplayer"
    compileSdk = 36

    lint {
        checkReleaseBuilds = false
    }

    signingConfigs {
        if (hasValidSigningProps) {
            create("release") {
                storeFile = storeFileResolved!!
                storePassword = storePass
                keyAlias = keyAliasValue
                keyPassword = keyPass
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = false
            }
        }
    }

    defaultConfig {
        applicationId = "com.coecho.newebplayer"
        minSdk = 28
        targetSdk = 36
        versionCode = 5
        versionName = "0.3.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            if (hasValidSigningProps) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
}
