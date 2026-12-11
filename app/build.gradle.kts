import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Ключ подписи хранится ВНЕ репозитория (по умолчанию /workspace/news-widget-keys/keystore.properties).
val keyPropsFile = file(System.getenv("NEWS_WIDGET_KEYS") ?: "/workspace/news-widget-keys/keystore.properties")
val keyProps = Properties().apply { if (keyPropsFile.isFile) keyPropsFile.inputStream().use { load(it) } }

android {
    namespace = "com.shamil.newswidget"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.shamil.newswidget"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (keyProps.isNotEmpty()) {
            create("release") {
                storeFile = file(keyProps.getProperty("storeFile"))
                storePassword = keyProps.getProperty("storePassword")
                keyAlias = keyProps.getProperty("keyAlias")
                keyPassword = keyProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keyProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "2g"
            it.systemProperty("live", System.getProperty("live") ?: "")
            it.testLogging { showStandardStreams = System.getProperty("live") == "1" }
        }
    }
}

dependencies {
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.17.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.5.0")
    testImplementation("org.json:json:20240303")
}
