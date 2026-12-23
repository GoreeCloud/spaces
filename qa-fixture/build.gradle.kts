plugins { id("com.android.application") }
android {
    namespace = "com.goreecloud.spaces.qa"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.goreecloud.spaces.qa"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "1"
    }
    // Harmless stand-ins with different names and pictures. "base" is the one most tests use.
    flavorDimensions += "app"
    productFlavors {
        create("base") { dimension = "app"; resValue("string", "qa_name", "Spaces QA Fixture"); resValue("color", "qa_back", "#4B5563") }
        create("bank") { dimension = "app"; applicationIdSuffix = ".bank"; resValue("string", "qa_name", "Bank"); resValue("color", "qa_back", "#1F6F8B") }
        create("chat") { dimension = "app"; applicationIdSuffix = ".chat"; resValue("string", "qa_name", "Chat"); resValue("color", "qa_back", "#6A4FCF") }
        create("mail") { dimension = "app"; applicationIdSuffix = ".mail"; resValue("string", "qa_name", "Mail"); resValue("color", "qa_back", "#2F67C9") }
        create("notes") { dimension = "app"; applicationIdSuffix = ".notes"; resValue("string", "qa_name", "Notes"); resValue("color", "qa_back", "#A86400") }
    }
    buildFeatures { resValues = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
