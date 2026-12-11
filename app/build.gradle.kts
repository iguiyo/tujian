plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.iguiyo.tujian"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.iguiyo.tujian"
        minSdk = 26
        targetSdk = 35
        versionCode = 34
        versionName = "1.1.4"
        vectorDrawables.useSupportLibrary = true
        resourceConfigurations += listOf("zh", "en")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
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

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

// 可选：接入 llama.cpp 原生推理库（需要本地安装 NDK，使用 -PwithLlama=true 开启）
if (project.hasProperty("withLlama")) {
    val ndkRoot = file("${rootDir}/ndk/27.0.12077973").absolutePath
    val cmakeVersion = "3.22.1"
    android {
        ndkVersion = "27.2.12479018"
        ndkPath = ndkRoot
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                // 使用项目内置的官方 CMake 3.22.1（自带 ninja，AGP 8.7.x 兼容）
                version = cmakeVersion
            }
        }
        defaultConfig {
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    implementation("androidx.navigation:navigation-compose:2.8.4")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

// 项目路径含中文时，JDK 17 的 @argfile 会按系统编码（GBK）解析 UTF-8 类路径，导致测试类找不到。
// 若检测到 JDK 18+（默认 UTF-8），则用它启动测试工作进程；可用 -PtestJava=<java 路径> 覆盖。
val testJavaPath: String? = (project.findProperty("testJava") as String?)
    ?.takeIf { file(it).exists() }
    ?: listOf(
        "C:/Program Files/Android/Android Studio/jbr/bin/java.exe",
        "C:/Program Files/Java/latest/bin/java.exe"
    ).firstOrNull { file(it).exists() }

tasks.withType<Test>().configureEach {
    testJavaPath?.let { executable = it }
    jvmArgs("-Dfile.encoding=UTF-8")
    systemProperty("file.encoding", "UTF-8")
}
