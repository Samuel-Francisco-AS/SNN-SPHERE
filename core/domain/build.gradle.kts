plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-library`
}
group = "dev.snnsphere"
version = "0.1.0"
dependencies { api(libs.kotlinx.coroutines.core) }
kotlin { jvmToolchain(21) }
