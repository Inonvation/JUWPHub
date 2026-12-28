pluginManagement {
    repositories {
        // 国内网络直连 dl.google.com 常被 TLS 重置；阿里云 Google 镜像同源，保留 google() 兜底。
        maven("https://maven.aliyun.com/repository/google")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

rootProject.name = "JUWPHub"
include(":app")
