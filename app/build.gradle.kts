plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.android)
}

android {
  namespace = "com.example"
  compileSdk = 37

  defaultConfig {
    applicationId = "com.zaswix.edition"
    minSdk = 24
    targetSdk = 37
    versionCode = 1
    versionName = "1.0"
  }

  signingConfigs {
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
      val appSigning = signingConfigs.findByName("appSigning")
      if (appSigning != null) {
        signingConfig = appSigning
      } else {
        signingConfig = signingConfigs.getByName("debug")
      }
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }
  kotlinOptions {
    jvmTarget = "21"
  }
  buildFeatures {
    compose = true
  }
  lint {
    abortOnError = false
    checkReleaseBuilds = false
  }
  composeOptions {
    kotlinCompilerExtensionVersion = "1.5.10"
  }
}

configurations.all {
  resolutionStrategy {
    force("androidx.compose.material:material:1.3.0")
    force("androidx.compose.material:material-ripple:1.3.0")
    force("androidx.compose.runtime:runtime:1.3.0")
    force("androidx.compose.runtime:runtime-saveable:1.3.0")
    force("androidx.savedstate:savedstate:1.2.0")
    force("androidx.savedstate:savedstate-ktx:1.2.0")
  }
}

dependencies {
  implementation("androidx.savedstate:savedstate:1.2.0")
  implementation("androidx.savedstate:savedstate-ktx:1.2.0")
  implementation(libs.androidx.activity.compose)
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
