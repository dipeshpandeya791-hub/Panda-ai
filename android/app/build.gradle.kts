plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Optional stable signing key. Without these variables the debug key of the build machine is used.
val keystorePath: String? = System.getenv("SPANDA_KEYSTORE")

android {
    namespace = "app.spanda"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.spanda.assistant"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("stable") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("SPANDA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SPANDA_KEY_ALIAS")
                keyPassword = System.getenv("SPANDA_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (keystorePath != null) signingConfig = signingConfigs.getByName("stable")
        }
        release {
            isMinifyEnabled = false
            if (keystorePath != null) signingConfig = signingConfigs.getByName("stable")
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

// Single sources of truth outside the Android tree, copied into the APK at build time.
abstract class SharedAssetsTask : DefaultTask() {
    @get:InputFile abstract val tools: RegularFileProperty
    @get:InputFile abstract val tokens: RegularFileProperty
    @get:InputFile abstract val panda: RegularFileProperty
    @get:InputFile abstract val spider: RegularFileProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        out.resolve("characters").mkdirs()
        tools.get().asFile.copyTo(out.resolve("tools.json"))
        tokens.get().asFile.copyTo(out.resolve("tokens.json"))
        panda.get().asFile.copyTo(out.resolve("characters/panda.json"))
        spider.get().asFile.copyTo(out.resolve("characters/spider.json"))
    }
}

val sharedAssets = tasks.register<SharedAssetsTask>("sharedAssets") {
    val repo = rootProject.layout.projectDirectory.dir("..")
    tools.set(repo.file("shared/tools.json"))
    tokens.set(repo.file("design/tokens.json"))
    panda.set(repo.file("design/characters/panda/frames.json"))
    spider.set(repo.file("design/characters/spider/frames.json"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(sharedAssets, SharedAssetsTask::outputDir)
    }
}

tasks.withType<Test>().configureEach {
    testLogging { events("passed", "failed", "skipped") }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":automation"))

    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.savedstate)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
}
