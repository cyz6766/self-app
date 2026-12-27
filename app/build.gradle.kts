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
        versionCode = 3
        versionName = "1.2.0-ctv"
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


// Build-time launcher icon drawn by us: red rounded square, white letter C + play triangle
val generateLauncherIcon = tasks.register("generateLauncherIcon") {
    doLast {
        val sizes = mapOf("mipmap-mdpi" to 48, "mipmap-hdpi" to 72, "mipmap-xhdpi" to 96, "mipmap-xxhdpi" to 144, "mipmap-xxxhdpi" to 192)
        for ((dir, size) in sizes) {
            val img = java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            val g = img.createGraphics()
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
            g.color = java.awt.Color(255, 0, 51)
            g.fillRoundRect(0, 0, size, size, size / 4, size / 4)
            g.color = java.awt.Color.WHITE
            g.stroke = java.awt.BasicStroke(size / 9f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND)
            val m = size / 5
            g.drawArc(m, m, size - 2 * m, size - 2 * m, 55, 250)
            val cx = size * 55 / 100; val cy = size / 2; val w = size / 5; val h = size / 3
            g.fillPolygon(intArrayOf(cx - w / 2, cx - w / 2, cx + w), intArrayOf(cy - h / 2, cy + h / 2, cy), 3)
            g.dispose()
            val outDir = project.file("src/main/res/" + dir)
            outDir.mkdirs()
            javax.imageio.ImageIO.write(img, "png", java.io.File(outDir, "ic_launcher.png"))
        }
    }
}
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Resources") }.configureEach { dependsOn(generateLauncherIcon) }
