import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin: command understanding, safety rules, offline helpers. No Android classes.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(libs.serialization.json)
    testImplementation(libs.junit)
}

tasks.test {
    testLogging { events("passed", "failed", "skipped") }
    // Tests read the same tools.json that ships in the app.
    systemProperty("spanda.tools", rootProject.file("../shared/tools.json").absolutePath)
}
