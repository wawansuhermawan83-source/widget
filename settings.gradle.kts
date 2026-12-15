pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "GlassClockWidget"
include(":app", ":livewallpaper", ":MangaFlow:app", ":virtualsensor")
project(":MangaFlow:app").projectDir = file("MangaFlow/app")
