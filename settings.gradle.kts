pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google(); mavenCentral()
        maven("https://maven.aliyun.com/repository/public") { content { includeGroup("de.robv.android.xposed") } }
    }
}
rootProject.name = "EarStats"
include(":app")
