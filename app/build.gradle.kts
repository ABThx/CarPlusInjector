import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "top.workbuddy.carplusinjector"
    // compileSdk 37 is required by io.github.libxposed:interface:102.0.0 (minCompileSdk).
    // targetSdk / minSdk stay 35 (runtime behavior unchanged).
    compileSdk = 37

    defaultConfig {
        applicationId = "top.workbuddy.carplusinjector"
        minSdk = 35
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }

    signingConfigs {
        create("release") {
            val props = Properties()
            val propsFile = rootProject.file("keystore/keystore.properties")
            if (propsFile.exists()) {
                propsFile.inputStream().use { props.load(it) }
            }
            storeFile = rootProject.file(props.getProperty("storeFile", "keystore/release.jks"))
            storePassword = props.getProperty("storePassword")
            keyAlias = props.getProperty("keyAlias", "carplus")
            keyPassword = props.getProperty("keyPassword")
        }
    }

    packaging {
        resources {
            // kotlin_builtins are compile-time metadata only; not needed at runtime -> smaller APK
            excludes += setOf("kotlin/**")
        }
    }

    buildTypes {
        release {
            // R8 + resource shrinking. 若提供了 keystore/keystore.properties 则使用正式签名；
            // 否则回退到 debug 签名，保证开箱即可构建出可安装的 APK。
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (rootProject.file("keystore/keystore.properties").exists())
                signingConfigs.getByName("release")
            else
                signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // libxposed modern Xposed module API — provided by LSPosed at runtime, never packaged
    compileOnly("io.github.libxposed:api:102.0.0")

    // libxposed service — module app <-> framework communication (remote preferences)
    implementation("io.github.libxposed:service:102.0.0")
    // No other runtime dependencies: list/search/theme are framework widgets, and
    // pull-to-refresh is implemented natively (see MainActivity).
}
