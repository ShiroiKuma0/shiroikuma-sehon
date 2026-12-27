import java.util.Properties

// :core — pure Kotlin/JVM, no Android imports. Everything that touches a book's bytes lives here,
// so that it is unit-tested on the PC against real books.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    testImplementation(libs.junit)
}

// Tests against real books read the library's path from local.properties (key "library.dir") and are
// skipped without it — no book, title or tag list of 白い熊 is ever committed.
tasks.withType<Test>().configureEach {
    val local = rootProject.file("local.properties")
    val libraryDir = if (local.exists()) {
        Properties().apply { local.inputStream().use { load(it) } }.getProperty("library.dir")
    } else null
    if (libraryDir != null) systemProperty("sehon.library.dir", libraryDir)
}
