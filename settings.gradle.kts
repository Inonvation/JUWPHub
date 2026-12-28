pluginManagement {
    repositories {
        // 国内网络直连 dl.google.com 常被 TLS 重置；阿里云 Google 镜像同源，保留 google() 兜底。
        // 该镜像不托管的构件（如 KSP 插件标记）在境外 IP 上会回 502，Gradle 把 5xx 当致命错误
        // 直接中止解析、不会再试后面的仓库，所以只让它查 Google Maven 托管的 group。
        maven("https://maven.aliyun.com/repository/google") {
            content {
                includeGroupByRegex("androidx\\..*")
                includeGroupByRegex("com\\.android(\\..*)?")
                includeGroupByRegex("com\\.google\\.android(\\..*)?")
                includeGroupByRegex("com\\.google\\.testing\\.platform(\\..*)?")
                includeGroupByRegex("com\\.google\\.prefab(\\..*)?")
            }
        }
        // 阿里云 public 镜像同源 Maven Central（KSP 等 Central 构件从这里解析）。
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven.aliyun.com/repository/google") {
            content {
                includeGroupByRegex("androidx\\..*")
                includeGroupByRegex("com\\.android(\\..*)?")
                includeGroupByRegex("com\\.google\\.android(\\..*)?")
                includeGroupByRegex("com\\.google\\.testing\\.platform(\\..*)?")
                includeGroupByRegex("com\\.google\\.prefab(\\..*)?")
            }
        }
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

rootProject.name = "JUWPHub"
include(":app")
