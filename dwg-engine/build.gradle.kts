plugins {
  alias(libs.plugins.android.library)
}

// Optional native SDK builds.
// Default builds succeed cleanly with zero proprietary SDK files installed.
// To compile native JNI code once an authorized SDK is placed locally, pass:
//   ./gradlew :app:assembleDebug -PenableOdaNative=true -PodaSdkDir=/path/to/oda/sdk
// or (GPLv3 obligations apply when distributing LibreDWG):
//   ./gradlew :app:assembleDebug -PenableLibreDwgNative=true -PlibreDwgDir=/path/to/libredwg
val enableOdaNative: Boolean =
  (findProperty("enableOdaNative")?.toString()?.toBooleanStrictOrNull()) == true
val enableLibreDwgNative: Boolean =
  (findProperty("enableLibreDwgNative")?.toString()?.toBooleanStrictOrNull()) == true
val enableNativeBuild: Boolean = enableOdaNative || enableLibreDwgNative
val odaSdkDir: String = findProperty("odaSdkDir")?.toString()?.trim().orEmpty()
val libreDwgDir: String = findProperty("libreDwgDir")?.toString()?.trim().orEmpty()

android {
  namespace = "com.dwgpro.engine"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    minSdk = 24
    consumerProguardFiles("consumer-rules.pro")

    // Default to 64-bit ARM for modern Android devices and ODA/LibreDWG binary footprint control.
    // Override with -PdwgAbiFilters=arm64-v8a,armeabi-v7a,x86_64 if multi-ABI SDK binaries are supplied.
    val requestedAbis = findProperty("dwgAbiFilters")
      ?.toString()
      ?.split(",")
      ?.map { it.trim() }
      ?.filter { it.isNotEmpty() }
      ?.takeIf { it.isNotEmpty() }
      ?: listOf("arm64-v8a")

    ndk {
      abiFilters += requestedAbis
    }

    buildConfigField("boolean", "ODA_NATIVE_ENABLED", enableOdaNative.toString())
    buildConfigField("boolean", "LIBREDWG_NATIVE_ENABLED", enableLibreDwgNative.toString())
    buildConfigField("String", "CONFIGURED_ABIS", "\"${requestedAbis.joinToString(",")}\"")

    if (enableNativeBuild) {
      externalNativeBuild {
        cmake {
          cppFlags += listOf("-std=c++17", "-Wall", "-Wextra")
          arguments += listOf(
            "-DANDROID_STL=c++_shared",
            "-DENABLE_ODA_SDK=${if (enableOdaNative) "ON" else "OFF"}",
            "-DENABLE_LIBREDWG=${if (enableLibreDwgNative) "ON" else "OFF"}",
            "-DODA_SDK_DIR=$odaSdkDir",
            "-DLIBREDWG_DIR=$libreDwgDir"
          )
        }
      }
    }
  }

  if (enableNativeBuild) {
    externalNativeBuild {
      cmake {
        path = file("src/main/cpp/CMakeLists.txt")
        version = "3.22.1"
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "consumer-rules.pro"
      )
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  buildFeatures {
    buildConfig = true
  }

  testOptions {
    unitTests {
      isReturnDefaultValues = true
    }
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}
