pluginManagement {
    plugins {
        kotlin("jvm") version "2.3.0"
    }
    repositories {
        gradlePluginPortal()
        mavenCentral()
        maven("https://maven.pkg.github.com/civhorizons/puppet") {
            name = "GitHubPackages"
            credentials(PasswordCredentials::class)
        }
    }
}

rootProject.name = "Horizons"
