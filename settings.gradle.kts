pluginManagement {
  repositories {
    val localMvn = file("/root/maven/localMvnRepository")
    if (localMvn.exists()) {
      maven { url = localMvn.toURI() }
    }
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

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
    val localMvn = file("/root/maven/localMvnRepository")
    if (localMvn.exists()) {
      maven { url = localMvn.toURI() }
    }
  }
}

rootProject.name = "Custom Pro Keyboard"

include(":app")
