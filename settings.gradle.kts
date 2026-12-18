pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Miroir Google de Maven Central, seulement pour les images Android de Robolectric (~150 Mo) :
        // depuis les runners GitHub, Maven Central les sert mal (404, téléchargements tronqués).
        maven("https://maven-central.storage-download.googleapis.com/maven2") {
            content { includeModule("org.robolectric", "android-all-instrumented") }
        }
    }
}

rootProject.name = "Geotpeu"
include(":app")
