plugins { alias(libs.plugins.kotlin.jvm) }
group = "dev.snnsphere"
version = "0.1.0"
kotlin { jvmToolchain(21) }
dependencies {
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.kotlin.test.junit5)
    testRuntimeOnly(libs.junit.jupiter.engine)
}
tasks.test { useJUnitPlatform() }
