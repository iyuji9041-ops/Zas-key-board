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

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    val localMvn = file("/root/maven/localMvnRepository")
    if (localMvn.exists()) {
      maven { url = localMvn.toURI() }
    }
    google()
    mavenCentral()
  }
}

rootProject.name = "Custom Pro Keyboard"

include(":app")
