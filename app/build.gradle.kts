import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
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

/**
 * 解析密钥库路径。
 * 这里不直接用 file()：它按 app 模块目录解析，而习惯上密钥常被放在仓库根目录，
 * 放错位置会报一句很难懂的 "Keystore file not found"。
 * 现在绝对路径原样使用，相对路径先找仓库根、再找 app 目录，两种摆法都能用。
 */
fun resolveStoreFile(path: String): File {
    val direct = File(path)
    if (direct.isAbsolute) return direct
    val atRoot = rootProject.file(path)
    if (atRoot.exists()) return atRoot
    return file(path)
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
    alias(libs.plugins.aboutlibraries)
}

// 引用项目不再手写：由插件在编译期扫描 gradle 依赖，生成库名/许可/主页链接。
aboutLibraries {
    export { prettyPrint = true }
}

android {
    namespace = "com.preciseclock.lh"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.preciseclock.lh"
        minSdk = 26
        targetSdk = 37
        // 版本名只显示主版本，形如 2.20；日期序号只留在 versionCode 里用于递增，不再对外展示。
        versionCode = 26122403
        versionName = "2.30"
        // 只打主流真机 ABI，去掉 x86/x86_64 模拟器库，减小安装包体积。
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        if (hasSigning) {
            create("release") {
                storeFile = resolveStoreFile(signingValue("storeFile", "SIGNING_STORE_FILE")!!)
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
        resources {
            // 依赖库各自带的许可证文件，内容重复且 App 内「引用项目」页已用 AboutLibraries 展示，
            // 打包进去纯占体积，统一排除。
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/**/LICENSE"
            excludes += "META-INF/**/LICENSE.txt"
            excludes += "META-INF/**/NOTICE"
            excludes += "META-INF/**/NOTICE.txt"
            // Kotlin 模块元数据、依赖签名，运行时不需要。
            excludes += "META-INF/*.kotlin_module"
            excludes += "META-INF/*.version"
            excludes += "META-INF/DEPENDENCIES"
        }
        // 只保留真机主流 ABI：x86/x86_64 仅模拟器用，去掉省体积。
        jniLibs.excludes += listOf("x86", "x86_64")
    }

    // ---------- lint ----------
    lint {
        // 有新版本可用这类提示交给人工决定升级时机，不让它长期挂在报告里淹没真问题
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
        // 自适应图标必须放在 anydpi-v26，aapt2 不接受无版本限定符的 adaptive-icon；
        // minSdk 已是 26，这条目录提示属于工具口径，不构成真问题
        disable += setOf("ObsoleteSdkInt")
        // 主动只打 arm ABI 以减小体积，ChromeOS 的 x86_64 提示不适用
        disable += setOf("ChromeOsAbiSupport")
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
    // MiuiX（HyperOS 风格组件库），Android 专用构件；版本统一在 gradle/libs.versions.toml
    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.icons.symbol)
    implementation(libs.miuix.nav)

    // 液态玻璃（Glass）与模糊管线：官方 miuix-glass / miuix-blur
    implementation(libs.miuix.glass)
    implementation(libs.miuix.blur)
    // 上游示例用到的 EdgeStroke / 倾斜传感器 / RuntimeShader 工具
    implementation(libs.miuix.material)
    // squircle：主题预览卡连续曲率圆角与描边（KSU 原版 squircleBorder/squircleClip）
    implementation(libs.miuix.squircle)
    // hiddenapibypass：预测返回开关动态切换 ApplicationInfo.setEnableOnBackInvokedCallback（KSU 同款）
    implementation(libs.hiddenapibypass)

    implementation(libs.androidx.activity.compose)
    // 列表拖拽排序（长按整行起拖），Apache-2.0
    implementation(libs.reorderable)
    // 冷启动的第一帧：系统原生 SplashScreen，避免白屏闪一下
    implementation(libs.androidx.core.splashscreen)

    // 由 org.jetbrains.compose 插件提供版本
    implementation(compose.ui)
    implementation(compose.foundation)
    // Material 3 界面风格（与 KSU 一致），与 compose.ui 同版本线
    implementation(libs.compose.material3)
    // Material 图标（RadioButtonChecked/Unchecked 等），与 KSU 一致
    implementation(libs.androidx.material.icons.extended)
    // KSU Material 动态色板生成（Material You）
    implementation(libs.materialkolor)

    // JVM 单测：事件重复顺延、备份字段钳制等纯逻辑
    testImplementation(libs.junit)
    // 一言解析单测需要真实 org.json（android.jar 里的 org.json 在 JVM 单测是 stub）
    testImplementation(files("libs-orgjson.jar"))
}
