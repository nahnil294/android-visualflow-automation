// Pure Kotlin/JVM module: no Android dependencies, so all logic here is
// unit-testable on a plain JVM (fast CI, no emulator).
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
