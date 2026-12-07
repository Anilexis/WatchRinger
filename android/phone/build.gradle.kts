import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

fun loadExternalSigningProperties(): Properties? {
    val propsPath = System.getenv("WATCHRINGER_SIGNING_PROPS")
    if (!propsPath.isNullOrBlank()) {
        val file = File(propsPath)
        if (file.isFile) {
            return Properties().apply { file.inputStream().use { load(it) } }
        }
    }
    val storeFile = System.getenv("WATCHRINGER_KEYSTORE_PATH")
    val storePassword = System.getenv("WATCHRINGER_KEYSTORE_PASSWORD")
    val keyAlias = System.getenv("WATCHRINGER_KEY_ALIAS")
    val keyPassword = System.getenv("WATCHRINGER_KEY_PASSWORD")
    if (
        !storeFile.isNullOrBlank() &&
        !storePassword.isNullOrBlank() &&
        !keyAlias.isNullOrBlank() &&
        !keyPassword.isNullOrBlank()
    ) {
        return Properties().apply {
            setProperty("storeFile", storeFile)
            setProperty("storePassword", storePassword)
            setProperty("keyAlias", keyAlias)
            setProperty("keyPassword", keyPassword)
        }
    }
    return null
}

val externalSigning = loadExternalSigningProperties()

android {
    namespace = "com.watchringer.phone"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.watchringer.app"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-env"
    }

    signingConfigs {
        if (externalSigning != null) {
            create("release") {
                storeFile = File(externalSigning.getProperty("storeFile"))
                storePassword = externalSigning.getProperty("storePassword")
                keyAlias = externalSigning.getProperty("keyAlias")
                keyPassword = externalSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (externalSigning != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1")
    }
}

kotlin {
    jvmToolchain(27)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
