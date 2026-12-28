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
    // The XML pull parser the office converters read with. On the phone it is Android's own, so the
    // app carries none; the tests on the PC run with kXML.
    compileOnly("net.sf.kxml:kxml2:2.3.0")
    testImplementation("net.sf.kxml:kxml2:2.3.0")
    testImplementation(libs.junit)
}

// Tests against real books read two paths from local.properties and are skipped without them — no
// book, title or tag list of 白い熊 is ever committed. "library.dir": the library, whose file names
// are read. "samples.dir": books beside their conversions. "pdfs.dir": PDFs as they were bought.
tasks.withType<Test>().configureEach {
    val local = rootProject.file("local.properties")
    val properties = Properties().apply { if (local.exists()) local.reader(Charsets.UTF_8).use { load(it) } }
    properties.getProperty("library.dir")?.let { systemProperty("sehon.library.dir", it) }
    properties.getProperty("samples.dir")?.let { systemProperty("sehon.samples.dir", it) }
    System.getenv("SEHON_SAMPLES_DIR")?.let { systemProperty("sehon.samples.dir", it) }
    properties.getProperty("pdfs.dir")?.let { systemProperty("sehon.pdfs.dir", it) }
    // Where the PDF tests leave what they wrote, for a look with other programs; set by hand.
    System.getenv("SEHON_PDF_OUT")?.let { systemProperty("sehon.pdf.out", it) }
    // The same for the EPUB tests, and how many books of the library they take.
    System.getenv("SEHON_EPUB_OUT")?.let { systemProperty("sehon.epub.out", it) }
    System.getenv("SEHON_EPUB_COUNT")?.let { systemProperty("sehon.epub.count", it) }
    System.getenv("SEHON_EPUB_NOTES")?.let { systemProperty("sehon.epub.notes", it) }
    System.getenv("SEHON_KINDLE_EPUBS")?.let { systemProperty("sehon.kindle.epubs", it) }
    System.getenv("SEHON_DJVU_CHECK")?.let { systemProperty("sehon.djvu.check", it) }
    System.getenv("SEHON_DOCUMENTS")?.let { systemProperty("sehon.documents", it) }
    System.getenv("SEHON_REPAIR_COUNT")?.let { systemProperty("sehon.repair.count", it) }
    maxHeapSize = "2g"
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
