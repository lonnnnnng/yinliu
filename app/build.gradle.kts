plugins {
    id("com.android.application")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.lonnnnnng.musicplayer"
    // long: QuickJS 的原生执行中断接口要求 API 37 编译；运行目标和最低系统版本保持原有兼容范围。
    compileSdk = 37

    defaultConfig {
        applicationId = "com.lonnnnnng.musicplayer"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
    }

    // long: 正式签名由 CI 的加密 Secrets 注入，缺少签名文件时构建明确失败，防止误发未签名包。
    signingConfigs {
        create("release") {
            storeFile = file(providers.environmentVariable("ANDROID_RELEASE_KEYSTORE_PATH")
                .getOrElse("${rootProject.projectDir}/signing/not-configured.jks"))
            storePassword = providers.environmentVariable("ANDROID_RELEASE_STORE_PASSWORD").orNull
            keyAlias = providers.environmentVariable("ANDROID_RELEASE_KEY_ALIAS").orNull
            keyPassword = providers.environmentVariable("ANDROID_RELEASE_KEY_PASSWORD").orNull
        }
    }

    buildTypes {
        debug {
            // long: 真机回归使用独立包名，避免 debug 签名覆盖用户的正式版和已导入音源。
            applicationIdSuffix = if (providers.gradleProperty("isolatedPlaybackTests").orNull == "true") ".regression" else ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.05.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.datastore:datastore-preferences:1.2.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.room:room-ktx:2.8.4")
    implementation("androidx.room:room-runtime:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")

    implementation("androidx.media3:media3-exoplayer:1.10.1")
    implementation("androidx.media3:media3-session:1.10.1")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("io.github.dokar3:quickjs-kt:1.0.18")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:core:1.7.0")
    // long: 测试运行器由系统按类名加载，必须直接声明，避免依赖无用的 UI 测试库间接提供。
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
