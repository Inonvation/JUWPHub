plugins {
    // AGP 9 起 Kotlin 由 AGP 内置（gradle.properties 的 android.builtInKotlin=true），
    // 不再应用 org.jetbrains.kotlin.android；Compose/序列化编译器插件仍按 Kotlin 版本声明。
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0" apply false
    id("com.google.devtools.ksp") version "2.3.16" apply false
}
