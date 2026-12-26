// AGP 9 compiles Kotlin itself and refuses the `org.jetbrains.kotlin.android`
// plugin. Pin the compiler through the kotlin-gradle-plugin on this classpath.
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.21")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
