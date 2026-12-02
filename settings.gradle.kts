pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google(); mavenCentral()
        // NewPipeExtractor hanya tersedia lewat JitPack.
        maven("https://jitpack.io") { content { includeGroup("com.github.teamnewpipe.NewPipeExtractor"); includeGroup("com.github.teamnewpipe") } }
    }
}
rootProject.name = "Lunatide"
include(":app")
