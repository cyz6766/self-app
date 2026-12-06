plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.oyd.hisensehub"
    compileSdk = 33

    defaultConfig {
        applicationId = "com.oyd.hisensehub"
        minSdk = 19          // 向下兼容至 Android 4.4 (KitKat)
        targetSdk = 33
        versionCode = 1
        versionName = "1.0.0-legacy"
        multiDexEnabled = true // 老系统方法数超65535必须开启分包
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
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.recyclerview:recyclerview:1.3.1")
    implementation("androidx.cardview:cardview:1.0.0")

    // 轻量图片加载 (兼容 Android 4.4)
    implementation("com.github.bumptech.glide:glide:4.15.1")

    // ExoPlayer 2.18.7 (最后一个完美支持 API 19 的经典版本)
    val exoVersion = "2.18.7"
    implementation("com.google.android.exoplayer:exoplayer-core:$exoVersion")
    implementation("com.google.android.exoplayer:exoplayer-ui:$exoVersion")
    implementation("com.google.android.exoplayer:extension-okhttp:$exoVersion")

    // OkHttp 3.12.x (专门支持 Android 4.4 的官方 LTS 长期支持分支)
    implementation("com.squareup.okhttp3:okhttp:3.12.13")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.6.4")

    // 极轻量内置 HTTP 服务 (用于手机扫码/网页给电视推送配置)
    implementation("org.nanohttpd:nanohttpd:2.3.1")
}
