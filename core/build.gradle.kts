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

// Tests against real books read two paths from local.properties and are skipped without them — no
// book, title or tag list of 白い熊 is ever committed. "library.dir": the library, whose file names
// are read. "samples.dir": books beside their conversions.
tasks.withType<Test>().configureEach {
    val local = rootProject.file("local.properties")
    val properties = Properties().apply { if (local.exists()) local.reader(Charsets.UTF_8).use { load(it) } }
    properties.getProperty("library.dir")?.let { systemProperty("sehon.library.dir", it) }
    properties.getProperty("samples.dir")?.let { systemProperty("sehon.samples.dir", it) }
    testLogging { showStandardStreams = true }
}

// The tags the app carries, read from the names of the library's books ("library.dir" in
// local.properties) into app/src/main/assets/tags.txt. Run by hand when the library has new tags;
// no build runs it.
tasks.register<JavaExec>("updateTags") {
    group = "sehon"
    description = "Writes app/src/main/assets/tags.txt from the names in the library."
    val local = rootProject.file("local.properties")
    val library = Properties().apply { if (local.exists()) local.reader(Charsets.UTF_8).use { load(it) } }.getProperty("library.dir")
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("shiroikuma.sehon.core.tool.TagList")
    args(library ?: "", rootProject.file("app/src/main/assets/tags.txt").path)
    doFirst { require(library != null) { "local.properties names no library.dir" } }
}
