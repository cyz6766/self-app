plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.oyd.hisensehub"
    compileSdk = 33

    defaultConfig {
        applicationId = "com.oyd.hisensehub"
        minSdk = 19          // 完美兼容 Android 4.4+
        targetSdk = 33
        versionCode = 1
        versionName = "1.0.0-legacy"
        multiDexEnabled = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
}

dependencies {
    implementation("androidx.multidex:multidex:2.0.1")
    // 全部锁定为完美支持 API 19 (Android 4.4) 的经典版本，杜绝 minSdk 冲突
    implementation("androidx.appcompat:appcompat:1.4.2")
    implementation("androidx.recyclerview:recyclerview:1.2.1")
    implementation("androidx.cardview:cardview:1.0.0")

    // Glide 4.13.2 (支持 API 19)
    implementation("com.github.bumptech.glide:glide:4.13.2")

    // ExoPlayer 2.16.1 (不强制要求 API 21 的稳定版本)
    val exoVersion = "2.16.1"
    implementation("com.google.android.exoplayer:exoplayer-core:$exoVersion")
    implementation("com.google.android.exoplayer:exoplayer-ui:$exoVersion")
    implementation("com.google.android.exoplayer:extension-okhttp:$exoVersion")

    // OkHttp 3.12.13 (官方 Android 4.4 专属长期支持版)
    implementation("com.squareup.okhttp3:okhttp:3.12.13")
    implementation("com.google.code.gson:gson:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.6.4")

    // 内置手机网页配置服务器
    implementation("org.nanohttpd:nanohttpd:2.3.1")
}
