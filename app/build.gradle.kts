plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.goreecloud.spaces"
    // GoreeCloud UI needs this to build. Behavior on phones follows targetSdk.
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.goreecloud.spaces"
        minSdk = 30
        targetSdk = 36
        versionCode = 14
        versionName = "0.1.0-dev.14"
        testInstrumentationRunner = "com.goreecloud.spaces.ImportQaRunner"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
    // Keeps the build small enough for GoreeCloud's build store.
    packaging { dex { useLegacyPackaging = true } }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation("androidx.activity:activity-compose:1.11.0")
    // Brings the matching Compose and Material 3 with it.
    implementation("com.goreecloud.ui:gc-ui-compose:1.3.0")
    testImplementation("junit:junit:4.13.2")
}

// Synthetic payload only in the instrumentation APK, wired through the variant API.
abstract class GenerateImportQaAssets : DefaultTask() {
    @get:InputFile abstract val fixture: RegularFileProperty
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty
    @TaskAction fun generate() {
        val output = outputDirectory.file("qa-fixture.apk").get().asFile
        output.parentFile.mkdirs()
        fixture.get().asFile.copyTo(output, overwrite = true)
    }
}
val copyImportQaFixture = tasks.register<GenerateImportQaAssets>("copyImportQaFixture") {
    dependsOn(":qa-fixture:assembleBaseDebug")
    fixture.set(project(":qa-fixture").layout.buildDirectory.file("outputs/apk/base/debug/qa-fixture-base-debug.apk"))
    outputDirectory.set(layout.buildDirectory.dir("generated/importQaAssets"))
}
androidComponents.onVariants(androidComponents.selector().withBuildType("debug")) { variant ->
    variant.androidTest?.sources?.assets?.addGeneratedSourceDirectory(copyImportQaFixture, GenerateImportQaAssets::outputDirectory)
}
