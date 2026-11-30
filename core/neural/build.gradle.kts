plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-library`
}
group = "dev.snnsphere"
version = "0.1.0"
kotlin { jvmToolchain(17) }
dependencies {
    api(libs.kotlinx.coroutines.core)
    testImplementation(project(":core:domain"))
    testImplementation(libs.kotlin.test.junit5)
    testRuntimeOnly(libs.junit.jupiter.engine)
}
tasks.test { useJUnitPlatform() }
