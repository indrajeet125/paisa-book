import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
}

// --- Versioning: single source of truth in /version.properties ---
val versionFile = rootProject.file("version.properties")
val versionProps = Properties().apply { versionFile.inputStream().use { load(it) } }
val versionMajor = versionProps.getProperty("VERSION_MAJOR").toInt()
val versionMinor = versionProps.getProperty("VERSION_MINOR").toInt()
val versionPatch = versionProps.getProperty("VERSION_PATCH").toInt()
val appVersionName = "$versionMajor.$versionMinor.$versionPatch"

android {
    namespace = "com.example.expensetracker"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.example.expensetracker"
        minSdk = 24
        targetSdk = 36
        versionCode = versionMajor * 10000 + versionMinor * 100 + versionPatch
        versionName = appVersionName
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
      compose = true
      aidl = false
      buildConfig = false
      shaders = false
    }

    packaging {
      resources {
        excludes += "/META-INF/{AL2.0,LGPL2.1}"
      }
    }

    testOptions {
      unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    jvmToolchain(17)
}

ksp {
    // Exported schemas are committed so migrations can be reviewed and tested.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local database (Room on SQLite)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)

  // Backup file format
  implementation(libs.kotlinx.serialization.json)

  // Daily local job: recurring entries and reminders (no network)
  implementation(libs.androidx.work.runtime.ktx)

  // Fingerprint / face unlock
  implementation(libs.androidx.biometric)

  // On-device receipt text recognition (bundled model, works offline)
  implementation(libs.mlkit.text.recognition)

  // Local tests: jUnit, coroutines, Robolectric for Room on the JVM
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
  testImplementation(libs.androidx.test.ext.junit)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)

  // Coroutines
  implementation(libs.kotlinx.coroutines.android)
}

// --- Versioned APK copies: apk/v<version>/ExpenseTracker-v<version>-<type>.apk ---
listOf("debug", "release").forEach { type ->
  val capitalized = type.replaceFirstChar { it.uppercase() }
  // Plain strings computed now: the configuration cache cannot store references to this script.
  val apkName = "ExpenseTracker-v$appVersionName-$type.apk"
  val targetDir = "apk/v$appVersionName"
  val copyApk = tasks.register<Copy>("copy${capitalized}Apk") {
    description = "Copies the $type APK to $targetDir with the version in its name."
    from(layout.buildDirectory.dir("outputs/apk/$type")) { include("*.apk") }
    into(rootProject.layout.projectDirectory.dir(targetDir))
    rename { apkName }
  }
  tasks.matching { it.name == "assemble$capitalized" }.configureEach { finalizedBy(copyApk) }
}

// --- Version bump tasks: ./gradlew bumpMajor | bumpMinor | bumpPatch ---
fun registerBump(taskName: String, part: String) {
  val file = versionFile
  tasks.register(taskName) {
    group = "versioning"
    description = "Increments the $part version in version.properties."
    doLast {
      val props = Properties().apply { file.inputStream().use { load(it) } }
      var major = props.getProperty("VERSION_MAJOR").toInt()
      var minor = props.getProperty("VERSION_MINOR").toInt()
      var patch = props.getProperty("VERSION_PATCH").toInt()
      when (part) {
        "major" -> { major++; minor = 0; patch = 0 }
        "minor" -> { minor++; patch = 0 }
        else -> patch++
      }
      // Rewrite only the three values so the explanatory comments stay intact.
      val text = file.readText()
        .replace(Regex("""VERSION_MAJOR=\d+"""), "VERSION_MAJOR=$major")
        .replace(Regex("""VERSION_MINOR=\d+"""), "VERSION_MINOR=$minor")
        .replace(Regex("""VERSION_PATCH=\d+"""), "VERSION_PATCH=$patch")
      file.writeText(text)
      println("Version is now $major.$minor.$patch")
    }
  }
}
registerBump("bumpMajor", "major")
registerBump("bumpMinor", "minor")
registerBump("bumpPatch", "patch")
