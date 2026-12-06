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
        versionCode = 151
        versionName = "1.51"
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

    bundle {
        language {
            // 应用内自带中英两套文案、并支持应用内切换语言（LocaleHelper），
            // 若按语言拆分，AAB 侧会只下发一种语言的资源，切换后可能落不到对应语言。
            enableSplit = false
        }
    }

    testOptions {
        unitTests {
            // 纯逻辑单测跑在 JVM 上，Android 桩方法返回默认值而不是抛 "not mocked"
            isReturnDefaultValues = true
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    // ---------- lint ----------
    lint {
        // 有新版本可用这类提示交给人工决定升级时机，不让它长期挂在报告里淹没真问题
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
        // 自适应图标必须放在 anydpi-v26，aapt2 不接受无版本限定符的 adaptive-icon；
        // minSdk 已是 26，这条目录提示属于工具口径，不构成真问题
        disable += setOf("ObsoleteSdkInt")
        // 图标是满幅设计稿，老式裁切提示不适用
        disable += setOf("IconLauncherShape")
        warningsAsErrors = true
        abortOnError = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    // MiuiX（HyperOS 风格组件库），Android 专用构件
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc04")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.5-rc04")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc04")
    implementation("top.yukonga.miuix.kmp:miuix-nav-android:0.9.5-rc04")

    // Kyant Backdrop：用于 iOS 26 风格真实背景采样与镜头折射

    // 液态玻璃（Glass）与模糊管线：官方 miuix-glass / miuix-blur
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc04")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:0.9.5-rc04")
    // 上游示例用到的 EdgeStroke / 倾斜传感器 / RuntimeShader 工具
    implementation("top.yukonga.miuix.kmp:miuix-material-android:0.9.5-rc04")

    // 统一图标：Material Symbols Rounded（官方图标集，粗细一致，全靠 ImageVector，无外部资源）
    implementation(compose.materialIconsExtended)
    implementation("androidx.activity:activity-compose:1.13.0")
    // 列表拖拽排序（长按整行起拖），Apache-2.0
    implementation("sh.calvin.reorderable:reorderable-android:3.1.0")
    // 冷启动的第一帧：系统原生 SplashScreen，避免白屏闪一下
    implementation("androidx.core:core-splashscreen:1.0.1")
    // 原生上岛：直接构 build miui.focus.param，跳过 HyperIsland 的代理转发
    implementation("io.github.d4viddf:hyperisland_kit:0.4.5")
    // 捐赠收款码：由现有微信/支付宝链接在本地编码生成二维码（纯 Java 核心包）
    implementation("com.google.zxing:core:3.5.4")

    // 由 org.jetbrains.compose 插件提供版本
    implementation(compose.ui)
    implementation(compose.foundation)

    // JVM 单测：事件重复顺延、备份字段钳制等纯逻辑
    testImplementation("junit:junit:4.13.2")
}
