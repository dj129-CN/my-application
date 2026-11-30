plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val javaVersion = libs.versions.javaVersion.get()

android {
    namespace = "com.example.noteflow.companion"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.example.noteflow.companion"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"

        manifestPlaceholders["mainProviderPermission"] =
            "com.example.noteflow.permission.ACCESS_NOTES"
        manifestPlaceholders["mainTodoPermission"] =
            "com.example.noteflow.permission.ACCESS_TODOS"
        buildConfigField("String", "MAIN_PACKAGE", "\"com.example.noteflow\"")
        buildConfigField("String", "MAIN_NOTE_AUTHORITY", "\"com.example.noteflow.provider\"")
        buildConfigField("String", "MAIN_TODO_AUTHORITY", "\"com.example.noteflow.todo\"")
        vectorDrawables.useSupportLibrary = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("debug")
            manifestPlaceholders["mainProviderPermission"] =
                "com.example.noteflow.debug.permission.ACCESS_NOTES"
            manifestPlaceholders["mainTodoPermission"] =
                "com.example.noteflow.debug.permission.ACCESS_TODOS"
            buildConfigField("String", "MAIN_PACKAGE", "\"com.example.noteflow.debug\"")
            buildConfigField(
                "String",
                "MAIN_NOTE_AUTHORITY",
                "\"com.example.noteflow.debug.provider\"",
            )
            buildConfigField(
                "String",
                "MAIN_TODO_AUTHORITY",
                "\"com.example.noteflow.debug.todo\"",
            )
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(javaVersion)
        targetCompatibility = JavaVersion.toVersion(javaVersion)
    }

    kotlinOptions {
        jvmTarget = javaVersion
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.material)

    testImplementation(libs.junit)
}
