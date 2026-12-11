pluginManagement {
    repositories {

        mavenLocal()
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        id("com.libmorgana.mirage") version "0.19.0"
        id("com.libmorgana.mirage.settings") version "0.19.0"
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenLocal()
        google()
        mavenCentral()
    }
}

rootProject.name = "SolWallet"
include(":app")

plugins {
    id("com.libmorgana.mirage.settings") version "0.19.0"
}
