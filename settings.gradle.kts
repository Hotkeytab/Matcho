pluginManagement {
    repositories {
        val mirror = providers.gradleProperty("matcho.offlineRepo").orNull
        if (mirror != null) {
            maven {
                url = file(mirror).toURI()
                metadataSources {
                    gradleMetadata()
                    mavenPom()
                }
            }
        } else {
            google {
                content {
                    includeGroupByRegex("com\\.android.*")
                    includeGroupByRegex("com\\.google.*")
                    includeGroupByRegex("androidx.*")
                }
            }
            mavenCentral()
            gradlePluginPortal()
        }
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        val mirror = providers.gradleProperty("matcho.offlineRepo").orNull
        if (mirror != null) {
            maven {
                url = file(mirror).toURI()
                metadataSources {
                    gradleMetadata()
                    mavenPom()
                }
            }
        } else {
            google()
            mavenCentral()
        }
    }
}

rootProject.name = "My Matchapp"
include(":app")
 