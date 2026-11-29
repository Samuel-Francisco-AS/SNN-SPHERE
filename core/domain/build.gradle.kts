plugins { alias(libs.plugins.kotlin.jvm) }
group = "dev.snnsphere"
version = "0.1.0"
dependencies { implementation(libs.kotlinx.coroutines.core) }
kotlin { jvmToolchain(21) }
