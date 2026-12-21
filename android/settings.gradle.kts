pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    maven {
      url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

// No toolchain auto-provisioning plugin here on purpose: it is resolved from the Gradle
// Plugin Portal on every configuration, and that lookup has now failed twice on the release
// runner ("was not found in any of the following sources"), blocking a release for a plugin
// we do not need. CI installs the JDK explicitly (setup-gradle java-version), and local
// developers already have one.

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    maven {
      url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
    }
    mavenCentral()
    maven { url = uri("https://maven.mozilla.org/maven2/") }
  }
}

rootProject.name = "Shiira"

include(":app")
include(":peerpayload")
