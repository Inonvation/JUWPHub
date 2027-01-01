import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

// 公告与版本日志的离线基线：仓库里的 docs-public/announce/feed.json 是唯一来源，
// 构建时复制为 assets/announce_feed.json（不手抄第二份）。新安装没联网也能看历史版本日志。
val syncAnnounceFeedAssets = tasks.register<Copy>("syncAnnounceFeedAssets") {
    from(rootProject.file("docs-public/announce/feed.json"))
    into(layout.buildDirectory.dir("generated/announceAssets"))
    rename { "announce_feed.json" }
}

// 正式签名配置从仓库根的 keystore.properties 读取（该文件与 release.jks 均不入库）。
// 缺失时回退 debug 签名，保证 clone 本仓库的人仍能 assembleRelease 做本地调试。
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}
val releaseStoreFile = keystoreProps.getProperty("storeFile")
    ?.let { rootProject.file(it) }
    ?.takeIf { it.exists() }

android {
    namespace = "edu.jxslu.schedule"
    // compileSdk 37.1（Android 17）：Glasmio 0.1.8 的 AAR 元数据要求 minCompileSdk=37.1。
    // 用 AGP 9 的新 DSL 指定 minorApiLevel；targetSdk 先保持 36，行为变更后置。
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "edu.jxslu.schedule"
        // Glasmio 0.1.8（仿 iOS 液态玻璃）AAR 的 minSdkVersion=31；Android 8–11 不再支持。
        minSdk = 31
        targetSdk = 36
        versionCode = 41
        versionName = "3.10.0"

        // 只发 64 位（2026-11-18）：高德 3dmap 带 arm64 19.1MB + v7a 12.8MB 两个 .so，
        // 两个都留 release 是 22.5MB，砍掉 v7a 回到 ~15MB（§5 的体积目标）。
        // 只发 64 位；真要支持 32 位老机，把这条去掉即可。
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    // 只留中英（2026-11-06）：androidx / material3 / glance 会带进 89 个 locale，
    // 实测 resources.arsc 里 88% 的 string 值是外语，本项目纯中文用不上。
    androidResources {
        localeFilters += listOf("zh", "en")
        // glasmio-icons 0.1.8 的 AAR 带整套 SF Symbols 目录（assets/glasmio/sfcompose/0..72.sfc + index/names，
        // 约 72MB）。苹果风只用脚本裁出的子集（app/src/main/assets/glasmio/sfcompose：73.sfc + index + names，
        // 约 1.0MB，见 scripts/trim-sf-symbols.ps1）：这里排除 AAR 的 0..72 切片，index.sfc / names.sfc
        // 由 app main assets 同名覆盖。升级 Glasmio 后若切片数变了，同步改这个范围并重跑脚本。
        ignoreAssetsPatterns += (0..72).map { "!$it.sfc" }
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // 包名隔离：debug 与 release 签名不同，同包名会互相覆盖安装（数据全丢）。
            // 加 .debug 后缀后是两个独立应用，可共存；应用名由 src/debug/res 覆盖为「JUWPHub Debug」。
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // 高德 key（2026-11-17）：绑定的是 **debug 包名 + 本机 debug.keystore 的 SHA1**，
            // 与 release 那个 key 完全独立——一个 key 只能绑一个包名，debug 带 .debug 后缀，
            // 所以两个包必须两个 key。空串时地图层回退 osmdroid 栅格。
            // manifest 里靠 ${amapKey} 占位符落到 meta-data，源码不出现 key 字面量。
            buildConfigField(
                "String",
                "AMAP_KEY",
                "\"${keystoreProps.getProperty("amapKeyDebug").orEmpty()}\"",
            )
            manifestPlaceholders["amapKey"] =
                keystoreProps.getProperty("amapKeyDebug").orEmpty()
        }
        release {
            // 有正式 keystore 用它；否则回退 AGP debug 签名（仅本地调试，不可对外分发）。
            // 注意：debug 与 release 签名不同，二者无法互相覆盖安装。
            signingConfig = if (releaseStoreFile != null) {
                signingConfigs.getByName("release")
            } else {
                logger.warn("keystore.properties 缺失，release 回退 debug 签名（仅限本地调试，勿对外分发）")
                signingConfigs.getByName("debug")
            }
            // 高德 key（2026-11-17）：绑 **release 包名 + release.jks 的 SHA1**。
            // 与 debug 那个 key 分开申请，混用会校验失败（包名与 SHA1 都对不上）。
            buildConfigField(
                "String",
                "AMAP_KEY",
                "\"${keystoreProps.getProperty("amapKeyRelease").orEmpty()}\"",
            )
            manifestPlaceholders["amapKey"] =
                keystoreProps.getProperty("amapKeyRelease").orEmpty()
            // 2026-09-21 起开启 R8 + 资源压缩：§5 的体积目标 ≤ 17MB（1.0.0 实测 17.9MB；
            // 2026-11-18 高德 SDK 进来后单 ABI 实测 16.1MB，目标随之从 15MB 放到 17MB），
            // 且笔记/作业的渲染内核又添了二十来个类。debug 构建不受影响（便于断点排查）。
            // 反射面已由 androidx 各组件的 consumer rules + proguard-rules.pro 覆盖；
            // 改这里之后必须装一次 release 包做冒烟（R8 的问题不会在编译期暴露）。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        // 「关于」卡片用 BuildConfig.VERSION_NAME 取版本，不再手写字符串
        buildConfig = true
    }
    sourceSets {
        getByName("main") {
            // AGP 9 的 Android SourceSet API 不再接受 Provider，先取 File 再加入；
            // 生成任务依赖由下面的 preBuild.dependsOn(syncAnnounceFeedAssets) 保证。
            assets.directories.add(layout.buildDirectory.dir("generated/announceAssets").get().asFile.absolutePath)
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // Glasmio 的许可文本在仓库 THIRD_PARTY_NOTICES.md 与应用 assets/licenses 里保留一份，
            // AAR 内的重复副本不再重复打包。
            excludes += "/META-INF/glasmio/**"
            excludes += "/META-INF/Glasmio-*"
            // androidx 各 AAR 自带的 LICENSE.txt 是同一份 Apache-2.0 的重复副本（11 份、压缩后约 33KB）；
            // 完整文本已在应用 assets/licenses/Apache-2.0.txt 与仓库 THIRD_PARTY_NOTICES.md 保留一份。
            excludes += "/META-INF/**/LICENSE.txt"
            // 运行期不读的构建元数据：coroutines 调试探针、版本控制信息、kotlin 编译器 builtins（包内无 kotlin-reflect）。
            excludes += "/DebugProbesKt.bin"
            excludes += "/META-INF/version-control-info.textproto"
            // androidx / kotlinx 各 AAR 自带的 META-INF/*.version 版本戳（约 80 个 9 字节小文件），
            // 运行期不读，条目头与中央目录占比远超内容本身（约 12KB）。
            excludes += "/META-INF/*.version"
            excludes += "/kotlin/**"
        }
        dex {
            // 与 MeiloX 一致：dex 在 APK 内走 deflate（安装时解压一次），下载体积优先。
            useLegacyPackaging = true
        }
        jniLibs {
            // 未使用 Glasmio 的 liquid menu morph，SDF 原生库不打包（约 134KB 压缩）。
            excludes += "**/libglasmio_liquid_menu_sdf.so"
            // 高德 3dmap 的两个 .so 合计 32MB（arm64 19.1 + v7a 12.8）。AGP 默认把它们
            // **不压缩**塞进 APK（为了安装后直接 mmap），实测 release 从 5.4MB 涨到 40.8MB。
            // 打开 legacy 打包后 .so 走 deflate：APK 回到十几 MB，代价是安装时解压一次、
            // 磁盘上多占一份。对分发的 APK 来说下载体积优先（2026-11-17 实测）。
            useLegacyPackaging = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

tasks.named("preBuild") {
    dependsOn(syncAnnounceFeedAssets)
}

// Room schema 导出目录（2026-11-06）：`exportSchema = true` 后 KSP 把每一版的 schema JSON
// 写到这里并入库。作用是把「实体改了但忘写迁移」变成一次可见的 schema diff ——
// Room 自己的运行时校验只在**升级设备**上跑，开发机全新安装永远不报。
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)

    // compileSdk 37.1 后对齐 MeiloX 的 AndroidX 版本组合。
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.navigation:navigation-compose:2.10.2")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    // material3 1.5 不再传递 material-icons-core；本仓仍用 Icons.Filled/AutoMirrored 的基础图标，
    // 显式声明（BOM 2026.12.00 管版本为 1.7.8）。
    implementation("androidx.compose.material:material-icons-core")

    // 仿 iOS 主题：Glasmio 0.1.8。只用 ui（传递 core/glass）；icons 的 SF Symbols 目录
    // 不使用也不打包，scaffold/preference 未使用，不引入。
    implementation("io.github.neoruaa.glasmio:glasmio-ui:0.1.8")
    implementation("io.github.kyant0:capsule:2.1.3")

    // 侧栏设置里第三方应用卡片的拖动排序（设置 → 侧栏）：LazyColumn 手柄即拖、边缘自动滚动、
    // 跨格用 animateItem 让位。Apache-2.0，声明见 THIRD_PARTY_NOTICES.md。
    implementation("sh.calvin.reorderable:reorderable:3.1.0")

    implementation("com.squareup.retrofit2:retrofit:2.12.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // 胖乖调试诊断用（BASIC 级，只打请求行不打 header，token/sign 不进日志）
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.jakewharton.retrofit:retrofit2-kotlinx-serialization-converter:1.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // 胖乖 Token 加密存储（DESIGN 4.16 决策 2）：EncryptedSharedPreferences，密钥在 Android Keystore
    implementation("androidx.security:security-crypto:1.1.0")

    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    // 桌面小组件（DESIGN §3.6 / §4.13）：Compose 风格 API，与项目技术栈一致。
    // 先保持 1.2.0 稳定版；若与 Compose 1.13 不兼容再单独评估。
    implementation("androidx.glance:glance-appwidget:1.2.0")
    // 小组件兜底刷新：WorkManager 15 分钟周期任务（进程被杀后仍能刷）
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    // 非传递：只用它的图标 AAR，不借它的依赖把 compose/core 的版本边界搅进来
    implementation("com.github.rikkahub:hugeicons-compose:1.5") {
        isTransitive = false
    }

    // 共享单车出码（DESIGN §3.9 / §4.18）：纯 Java 单 jar，无传递依赖；
    // 只用 core 的 QRCodeWriter，不引 zxing 的 Android 侧模块
    implementation("com.google.zxing:core:3.6.0")

    // 相机扫一扫（2026-09-29「车号识别联动」）：扫车身二维码识别车号。
    // journeyapps 封装了相机预览 + 连续解码 + 权限申请，自研 Camera2 方案成本不成比例；
    // 它自带 consumer proguard 规则，且复用上面的 zxing:core（版本对齐 3.x）
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    // U净 支付（DESIGN §4.37 P2）：官方支付宝 SDK，Maven Central 有正式坐标。
    // orderInfo 由 U净 服务端签发（payment/arguments），App 不经手资金；
    // 自带的 consumer proguard 规则随 AAR 生效，无需手动 keep。
    implementation("com.alipay.sdk:alipaysdk-android:15.8.43")

    // 附近单车地图（DESIGN §3.9 / §4.23）：osmdroid 6.1.20 的 POM 里没有 <dependencies>，
    // 不会拉进任何传递依赖，也不影响 androidx.core 的版本边界（对比 HugeIcons 那边的教训）。
    // 瓦片源是自建的高德栅格地址（见 ui/ebike/OsmMapView.kt），不用它的在线默认源。
    // 2026-11-17 起它退居**回退路径**：高德 SDK 拿不到底图（key 失效 / 初始化失败）时顶上。
    implementation("org.osmdroid:osmdroid-android:6.1.20")

    // 高德地图 SDK（2026-11-17）：矢量底图，楼栋与 POI 名称比天地图新，任意缩放都清晰。
    // 只取 3dmap（地图显示 + 绘制），**不引 location / search**：定位仍走系统 LocationManager
    // （BikeLocator），也不需要 POI 搜索——省一份体积和一份隐私声明。
    // jar 内是 `lib/<abi>/*.so`（Eclipse 老布局，AGP 会解包），arm64 19.1MB + v7a 12.8MB，
    // 这是 release 体积的主要增量，砍 ABI 前先看 §5 的体积目标。
    implementation("com.amap.api:3dmap:10.0.600")

    testImplementation("junit:junit:4.13.2")
}
