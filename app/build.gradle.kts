plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}

android {
  namespace = "com.example"
  compileSdk {
    version = release(37) {
      minorApiLevel = 2
    }
  }

  defaultConfig {
    applicationId = "com.zaswix.edition"
    minSdk = 24
    targetSdk = 37
    versionCode = 3
    versionName = "1.2.0"
  }

  signingConfigs {
    val releaseKeystoreFile = file("${rootDir}/release.keystore")
    val releaseStorePass = System.getenv("RELEASE_STORE_PASSWORD")
    val releaseKeyAlias = System.getenv("RELEASE_KEY_ALIAS")
    val releaseKeyPass = System.getenv("RELEASE_KEY_PASSWORD")
    if (releaseKeystoreFile.exists() &&
      !releaseStorePass.isNullOrBlank() &&
      !releaseKeyAlias.isNullOrBlank() &&
      !releaseKeyPass.isNullOrBlank()
    ) {
      create("releaseSigning") {
        storeFile = releaseKeystoreFile
        storePassword = releaseStorePass
        keyAlias = releaseKeyAlias
        keyPassword = releaseKeyPass
      }
    }

    val keystoreFile = file("${rootDir}/debug.keystore")
    if (keystoreFile.exists()) {
      create("appSigning") {
        storeFile = keystoreFile
        storePassword = "android"
        keyAlias = "androiddebugkey"
        keyPassword = "android"
      }
    }
  }

  buildTypes {
    debug {
      val appSigning = signingConfigs.findByName("appSigning")
      if (appSigning != null) {
        signingConfig = appSigning
      }
    }
    release {
      val releaseSigning = signingConfigs.findByName("releaseSigning")
      val appSigning = signingConfigs.findByName("appSigning")
      signingConfig = releaseSigning ?: appSigning ?: signingConfigs.getByName("debug")
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }
  buildFeatures {
    compose = true
  }
  lint {
    abortOnError = false
    checkReleaseBuilds = false
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  testImplementation(libs.junit)
  debugImplementation(libs.androidx.compose.ui.tooling)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
}
