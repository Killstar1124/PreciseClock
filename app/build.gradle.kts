import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

// 签名配置：优先读仓库根目录的 keystore.properties（已 gitignore），
// 其次读 CI 环境变量，两者都没有时不配置签名，assembleRelease 会产出未签名包。
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? =
    keystoreProps.getProperty(key) ?: System.getenv(env)
val hasSigning = signingValue("storeFile", "SIGNING_STORE_FILE") != null

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
    id("com.mikepenz.aboutlibraries.plugin") version "15.3.0"
}

// 引用项目不再手写：由插件在编译期扫描 gradle 依赖，生成库名/许可/主页链接。
aboutLibraries {
    export { prettyPrint = true }
}

android {
    namespace = "com.eta.preciseclock"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.eta.preciseclock"
        minSdk = 26
        targetSdk = 37
        versionCode = 126
        versionName = "1.26"
    }

    signingConfigs {
        if (hasSigning) {
            create("release") {
                storeFile = file(signingValue("storeFile", "SIGNING_STORE_FILE")!!)
                storePassword = signingValue("storePassword", "SIGNING_STORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "SIGNING_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (hasSigning) signingConfigs.getByName("release") else null
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        // miuix-nav 的 entry DSL 内联字节码以 JVM 21 编译。
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    // MiuiX（HyperOS 风格组件库），Android 专用构件
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc03")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.5-rc03")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc03")
    implementation("top.yukonga.miuix.kmp:miuix-nav-android:0.9.5-rc03")

    // Kyant Backdrop：用于 iOS 26 风格真实背景采样与镜头折射

    // 液态玻璃（Glass）与模糊管线：官方 miuix-glass / miuix-blur
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc03")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:0.9.5-rc03")
    // 上游示例用到的 EdgeStroke / 倾斜传感器 / RuntimeShader 工具
    implementation("top.yukonga.miuix.kmp:miuix-material-android:0.9.5-rc03")

    // 统一图标：Material Symbols Rounded（官方图标集，粗细一致，全靠 ImageVector，无外部资源）
    implementation(compose.materialIconsExtended)
    implementation("androidx.activity:activity-compose:1.13.0")
    // 列表拖拽排序（长按整行起拖），Apache-2.0
    implementation("sh.calvin.reorderable:reorderable-android:3.1.0")
    // 冷启动的第一帧：系统原生 SplashScreen，避免白屏闪一下
    implementation("androidx.core:core-splashscreen:1.0.1")
    // 原生上岛：直接构 build miui.focus.param，跳过 HyperIsland 的代理转发
    implementation("io.github.d4viddf:hyperisland_kit:0.4.5")

    // 由 org.jetbrains.compose 插件提供版本
    implementation(compose.ui)
    implementation(compose.foundation)

    // 第三方线性图标集（社区转译的 KMP ImageVector）：Lucide / Tabler / Heroicons，可在设置里切换。
    // 注意：outline 构件会经 common 模块再带一个同名 `-android-debug` 构件，与直接依赖的基础构件
    // 在 debug 构建下类重复（CheckDuplicateClasses 失败），这里把重复的 debug 传递件排除。
    implementation("com.composables:icons-lucide-cmp-android:2.2.1")
    implementation("com.composables:icons-tabler-cmp-android:2.2.1")
    implementation("com.composables:icons-tabler-outline-cmp-android:2.2.1") {
        exclude(group = "com.composables", module = "icons-tabler-cmp-android-debug")
    }
    implementation("com.composables:icons-heroicons-cmp-android:2.2.1")
    implementation("com.composables:icons-heroicons-outline-cmp-android:2.2.1") {
        exclude(group = "com.composables", module = "icons-heroicons-cmp-android-debug")
    }
}
