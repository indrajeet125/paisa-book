import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
// Google Play package name from version.properties; empty keeps the personal-APK id.
val playAppId = versionProps.getProperty("PLAY_APP_ID").orEmpty().trim()

// --- Size options ---
// Receipt scanning bundles ~11 MB of native code per CPU type. `-Plite` builds without it
// (src/lite stub instead of src/ocr; the scan button is hidden): ./gradlew assembleRelease -Plite
val liteBuild = providers.gradleProperty("lite").isPresent

// One APK that works on every phone by default. `-Psplit` also makes smaller per-phone-type
// APKs (64bit / 32bit) when they are needed: ./gradlew assembleRelease -Psplit
val splitApks = providers.gradleProperty("split").isPresent && !liteBuild

// Release signing: your own key from keystore.properties (git-ignored), with
// storeFile, storePassword, keyAlias, keyPassword. Without it the debug key is used, so a
// release APK installs over a debug one and keeps the data (fine for personal use only).
val keystoreFile = rootProject.file("keystore.properties")

android {
    namespace = "com.example.expensetracker"
    compileSdk = 36
    defaultConfig {
        applicationId = playAppId.ifEmpty { "com.example.expensetracker" }
        minSdk = 24
        targetSdk = 36
        versionCode = versionMajor * 10000 + versionMinor * 100 + versionPatch
        versionName = appVersionName
        // Phones only (ARM); x86 is for PC emulators. With -Psplit the ABI splits below decide instead.
        if (!splitApks) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    signingConfigs {
        if (keystoreFile.exists()) {
            create("release") {
                val keys = Properties().apply { keystoreFile.inputStream().use { load(it) } }
                storeFile = rootProject.file(keys.getProperty("storeFile"))
                storePassword = keys.getProperty("storePassword")
                keyAlias = keys.getProperty("keyAlias")
                keyPassword = keys.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // A debug APK (e.g. from GitHub CI, signed with a throwaway key) installs next to the real
        // app as a separate app with its own empty data, so it can never replace or touch it.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // R8 removes unused code and resources: the bulk of the debug APK's size.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    // With -Psplit: one APK per phone CPU type plus a universal one. x86 (emulators only) is left out.
    splits {
        abi {
            isEnable = splitApks
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    sourceSets {
        getByName("main") {
            kotlin.directories.add(if (liteBuild) "src/lite/java" else "src/ocr/java")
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

// Print every unit test as it finishes (PASSED / FAILED / SKIPPED), with the full error for failures.
tasks.withType<Test>().configureEach {
  testLogging {
    events("passed", "failed", "skipped")
    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
  }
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

  // On-device receipt text recognition (bundled model, works offline); left out with -Plite
  if (!liteBuild) implementation(libs.mlkit.text.recognition)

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

// --- Versioned APK copies: apk/v<version>/ExpenseTracker-v<version>-<type>[-lite][-<phones>]-<yyyy-MM-dd_HH-mm>.apk ---
// <phones> appears only with -Psplit: 64bit (most phones since 2017), 32bit (older phones) or all-phones (works everywhere,
// biggest). The time is when that APK was built, so new builds never overwrite older ones.
listOf("debug", "release").forEach { type ->
  val capitalized = type.replaceFirstChar { it.uppercase() }
  // Plain strings computed now: the configuration cache cannot store references to this script.
  val prefix = "ExpenseTracker-v$appVersionName-$type" + if (liteBuild) "-lite" else ""
  val splitPattern = """app-(.+)-$type\.apk"""
  val targetDir = "apk/v$appVersionName"
  val copyApk = tasks.register<Copy>("copy${capitalized}Apk") {
    description = "Copies the $type APKs to $targetDir with version, phone type and build time in their names."
    from(layout.buildDirectory.dir("outputs/apk/$type")) { include("*.apk") }
    into(rootProject.layout.projectDirectory.dir(targetDir))
    // app-arm64-v8a-release.apk -> ExpenseTracker-v2.0.0-release-64bit-2026-10-22_23-50.apk
    eachFile {
      val phones = when (val cpu = Regex(splitPattern).find(name)?.groupValues?.get(1)) {
        null -> null
        "arm64-v8a" -> "64bit"
        "armeabi-v7a" -> "32bit"
        "universal" -> "all-phones"
        else -> cpu
      }
      val built = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.ROOT).format(Date(lastModified))
      name = listOfNotNull(prefix, phones, built).joinToString("-") + ".apk"
    }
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

// --- Google Play upload file: the .aab goes next to the APKs, and a guard stops a Play build
// that still uses the com.example package name or the shared debug key. ---
val bundleTarget = "apk/v$appVersionName"
val bundlePrefix = "ExpenseTracker-v$appVersionName-play"
val copyBundle = tasks.register<Copy>("copyReleaseBundle") {
  description = "Copies the release .aab to $bundleTarget with version and build time in its name."
  from(layout.buildDirectory.dir("outputs/bundle/release")) { include("*.aab") }
  into(rootProject.layout.projectDirectory.dir(bundleTarget))
  eachFile { name = bundlePrefix + "-" + SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.ROOT).format(Date(lastModified)) + ".aab" }
}
tasks.matching { it.name == "bundleRelease" }.configureEach { finalizedBy(copyBundle) }

val hasOwnKey = keystoreFile.exists()
tasks.register("checkPlayReady") {
  description = "Fails unless the Play package name and an own signing key are set (see docs/play-store/README.md)."
  doLast {
    val problems = buildList {
      if (playAppId.isEmpty() || playAppId.startsWith("com.example")) add("Set PLAY_APP_ID in version.properties (Play rejects com.example).")
      if (!hasOwnKey) add("Create keystore.properties with your own upload key (docs/play-store/README.md, step 2).")
    }
    if (problems.isNotEmpty()) throw GradleException("Not ready for Google Play:\n- " + problems.joinToString("\n- "))
  }
}
