plugins {
    id("com.android.application")
}
val ciVersionCode = System.getenv("ANDROID_VERSION_CODE")?.trim()?.toIntOrNull() ?: 1
val ciVersionName = System.getenv("ANDROID_VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() } ?: "1.0.0"
// স্থায়ী (pinned) signing: CI-তে secrets থেকে keystore আসে, প্রতি Release-এ একই key,
// তাই আপডেট আগেরটার উপর install হয় ও ডেটা থাকে।
val ksPath = System.getenv("ANDROID_KEYSTORE_PATH")?.trim()?.takeIf { it.isNotEmpty() }
val requirePinned = System.getenv("ANDROID_REQUIRE_PINNED_SIGNING")?.trim()?.lowercase() == "true"
if (requirePinned && ksPath == null) {
    error("ANDROID_REQUIRE_PINNED_SIGNING=true but ANDROID_KEYSTORE_PATH unset; refusing ephemeral debug signing")
}
android {
    namespace = "com.farid.simvoicecall"
    // Galaxy A07 = Android 15 / One UI 7, তাই compile+target 35।
    // লোকাল sandbox-এ শুধু android-34 platform আছে (নেট নেই), CI sdkmanager দিয়ে 35 নামায়।
    compileSdk = 36
    defaultConfig {
        applicationId = "com.farid.simvoicecall"
        minSdk = 26
        targetSdk = 36
        versionCode = ciVersionCode
        versionName = ciVersionName
    }
    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            if (ksPath != null) {
                storeFile = file(ksPath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
                storeType = System.getenv("ANDROID_KEYSTORE_TYPE")?.trim()?.uppercase() ?: "PKCS12"
            }
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // CI-তে pinned key; লোকাল বিল্ডে (keystore ছাড়া) শুধু debug fallback
            signingConfig = if (ksPath != null) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debugConfig")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
dependencies {
    // কোনো AndroidX লাইব্রেরি নয় — শুধু framework API, APK ছোট রাখতে।
    testImplementation("junit:junit:4.13.2")
}
