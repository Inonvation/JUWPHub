pluginManagement {
    repositories {
        // 阿里云镜像只给本机（国内网络）用：GitHub runner（境外 IP）上阿里云对不存在的构件回 502，
        // Gradle 会把 5xx 当致命错误禁用整个仓库并中止解析（KSP 2.3.16 插件标记就这样解析失败），
        // 所以 CI（GitHub Actions 设 CI=true）只走官方仓库。
        if (System.getenv("CI").isNullOrBlank()) {
            // 国内网络直连 dl.google.com 常被 TLS 重置；阿里云 Google 镜像同源，保留 google() 兜底。
            maven("https://maven.aliyun.com/repository/google")
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (System.getenv("CI").isNullOrBlank()) {
            maven("https://maven.aliyun.com/repository/google")
        }
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

rootProject.name = "JUWPHub"
include(":app")
