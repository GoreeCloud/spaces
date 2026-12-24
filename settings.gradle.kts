pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories {
    google(); mavenCentral()
    // GoreeCloud UI, straight from its GitHub releases. Its checksums are pinned like all others.
    exclusiveContent {
        forRepository {
            ivy {
                url = uri("https://github.com/GoreeCloud/gc-ui/releases/download")
                patternLayout { artifact("v[revision]/[artifact]-[revision](-[classifier]).[ext]") }
                metadataSources { gradleMetadata() }
            }
        }
        filter { includeModule("com.goreecloud.ui", "gc-ui-compose") }
    }
} }
rootProject.name = "GoreeCloudSpaces"
include(":app", ":qa-fixture")
