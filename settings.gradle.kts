pluginManagement {
    repositories {
        // 国内网络直连 dl.google.com 常被 TLS 重置；阿里云 Google 镜像同源，保留 google() 兜底。
        maven("https://maven.aliyun.com/repository/google")
        // GitHub Actions runner 解析 Maven Central 不稳定（KSP 2.3.16 插件标记解析不到），
        // 阿里云 public 镜像同源 Central，放前面兜底；缺的构件会继续往下找 google()/mavenCentral()。
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

rootProject.name = "JUWPHub"
include(":app")
