import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.zip.ZipFile

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

// Off by default in Shiira: the inherited updater only knows Bansify's release feed.
val selfUpdateEnabled = (project.findProperty("selfUpdateEnabled") as? String)?.toBooleanStrictOrNull() ?: false
val splitAbis = (project.findProperty("splitAbis") as? String)?.toBooleanStrictOrNull() ?: false
val allAbis = (project.findProperty("allAbis") as? String)?.toBooleanStrictOrNull() ?: false
val universalApk = (project.findProperty("universalApk") as? String)?.toBooleanStrictOrNull() ?: false

android {
  namespace = "com.skonester.shiira.browser"
  compileSdk { version = release(37) }

  defaultConfig {
    applicationId = "com.skonester.shiira.browser"
    minSdk = 26
    targetSdk = 36
    // CI passes -PversionCode / -PversionName; local builds keep the defaults.
    versionCode = (project.findProperty("versionCode") as? String)?.toIntOrNull() ?: 1
    versionName = (project.findProperty("versionName") as? String)?.takeIf { it.isNotBlank() } ?: "1.1.0"
    buildConfigField("boolean", "SELF_UPDATE_ENABLED", selfUpdateEnabled.toString())
    buildConfigField("String", "ENGINE_VARIANT", "\"geckoview\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    // Debug builds keep arm64-v8a (+ x86_64) for fast iteration; release builds are universal.
    // CI passes -PsplitAbis=true for per-ABI + universal APKs, or -PallAbis=true for multi-ABI AABs.
    if (!splitAbis && !allAbis) {
      ndk {
        abiFilters += listOf("arm64-v8a")
      }
    } else if (allAbis) {
      // Keep multi-ABI Play Store AABs strictly arm64-v8a + armeabi-v7a (no x86_64 bloat).
      ndk {
        abiFilters += listOf("arm64-v8a", "armeabi-v7a")
      }
    }
  }

  if (splitAbis) {
    splits {
      abi {
        isEnable = true
        reset()
        include("arm64-v8a", "armeabi-v7a")
        isUniversalApk = universalApk
      }
    }
  }

  androidResources {
    localeFilters += listOf("en")
  }

  // Release signing comes from the environment (CI secrets); a missing keystore only
  // affects assembleRelease, never assembleDebug. Debug builds use the standard
  // ~/.android/debug.keystore that the Android Gradle Plugin creates on first use.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH")
      if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
        storeFile = file(keystorePath)
        storePassword = System.getenv("KEYSTORE_PASSWORD") ?: System.getenv("STORE_PASSWORD")
        keyAlias = System.getenv("KEY_ALIAS") ?: "upload"
        keyPassword = System.getenv("KEY_PASSWORD")
      }
    }
  }

  buildTypes {
    release {
      isCrunchPngs = true
      // R8 trims code and unused resources; rules for Room, Compose, GeckoView and JS bridges
      // live in proguard-rules.pro.
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Signed only when KEYSTORE_PATH points at a real keystore (CI release builds).
      if (signingConfigs.getByName("release").storeFile != null) {
        signingConfig = signingConfigs.getByName("release")
      }
      // Shiira releases are one universal APK, for every CPU GeckoView supports (it has no
      // 32-bit x86 engine).
      if (!splitAbis && !allAbis) {
        ndk {
          abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
      }
    }
    debug {
      // Default debug signing: no committed keystore required.
      if (!splitAbis && !allAbis) {
        ndk {
          abiFilters += listOf("x86_64")
        }
      }
    }
  }
  packaging {
    jniLibs {
      useLegacyPackaging = true
    }
    resources {
      excludes += setOf(
        "META-INF/*.version",
        "META-INF/proguard/*",
        "META-INF/com.android.tools/**",
        "META-INF/LICENSE*",
        "META-INF/NOTICE*",
        "META-INF/AL2.0",
        "META-INF/LGPL2.1",
        "DebugProbesKt.bin",
        "kotlin-tooling-metadata.json"
      )
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.systemProperty(
          "robolectric.dependency.repo.url",
          "https://maven-central.storage-download.googleapis.com/maven2"
        )
      }
    }
  }
  lint {
    baseline = file("lint-baseline.xml")
    checkReleaseBuilds = false
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

abstract class StripInstallPackagesPermissionTask : DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val mergedManifest: RegularFileProperty

  @get:OutputFile
  abstract val updatedManifest: RegularFileProperty

  @TaskAction
  fun stripPermission() {
    val content = mergedManifest.get().asFile.readText(Charsets.UTF_8)
    val stripped = content.replace(
      Regex("""\s*<uses-permission\s+android:name="android\.permission\.REQUEST_INSTALL_PACKAGES"\s*/>"""),
      ""
    )
    updatedManifest.get().asFile.writeText(stripped, Charsets.UTF_8)
  }
}

if (!selfUpdateEnabled) {
  androidComponents.onVariants { variant ->
    val taskName = "stripInstallPackagesPermission${variant.name.replaceFirstChar { it.uppercase() }}"
    val taskProvider = tasks.register<StripInstallPackagesPermissionTask>(taskName)
    variant.artifacts.use(taskProvider)
      .wiredWithFiles(
        StripInstallPackagesPermissionTask::mergedManifest,
        StripInstallPackagesPermissionTask::updatedManifest
      )
      .toTransform(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST)
  }
}

// The licenses the app has to show (Settings > About > Licenses) are the repository's own notice
// files, copied into assets/licenses at build time so there is only one copy to keep up to date.
abstract class CopyLicenseAssetsTask : DefaultTask() {
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.NAME_ONLY)
  abstract val notices: ConfigurableFileCollection

  @get:InputFile
  @get:PathSensitive(PathSensitivity.NAME_ONLY)
  abstract val appLicense: RegularFileProperty

  @get:OutputDirectory
  abstract val outputDirectory: DirectoryProperty

  @TaskAction
  fun copyLicenses() {
    val target = outputDirectory.get().asFile.resolve("licenses")
    target.deleteRecursively()
    target.mkdirs()
    check(!notices.isEmpty) { "No license files found in THIRD_PARTY_NOTICES." }
    notices.forEach { it.copyTo(target.resolve(it.name)) }
    appLicense.get().asFile.copyTo(target.resolve("shiira-LICENSE.txt"))
  }
}

androidComponents.onVariants { variant ->
  val copyLicenses = tasks.register<CopyLicenseAssetsTask>(
    "copyLicenseAssets${variant.name.replaceFirstChar { it.uppercase() }}"
  ) {
    notices.from(rootProject.fileTree("../THIRD_PARTY_NOTICES") { include("*.txt") })
    appLicense.set(rootProject.file("../LICENSE"))
  }
  variant.sources.assets?.addGeneratedSourceDirectory(copyLicenses, CopyLicenseAssetsTask::outputDirectory)
}

tasks.register("verifyReleaseApkSize") {
  group = "verification"
  description = "Verifies that built release APKs stay within their size budgets."
  mustRunAfter("assembleRelease")
  val releaseDirProvider = layout.buildDirectory.dir("outputs/apk/release")
  val expectSplitAbis = splitAbis
  val allowUniversalApk = universalApk
  doLast {
    val releaseDir = releaseDirProvider.get().asFile
    val apks = releaseDir.walkTopDown().filter { it.isFile && it.extension == "apk" }.toList()
    check(apks.isNotEmpty()) { "No release APK found in ${releaseDir.absolutePath}. Run assembleRelease first." }
    if (expectSplitAbis && !allowUniversalApk) {
      check(apks.none { it.name.contains("universal", ignoreCase = true) }) {
        "FAIL: Unexpected universal APK generated when universalApk=false."
      }
    }
    apks.forEach { apk ->
      val isUniversal = apk.name.contains("universal", ignoreCase = true) || !expectSplitAbis
      val limitMb = if (isUniversal) 360L else 110L
      val limitBytes = limitMb * 1024L * 1024L
      val sizeBytes = apk.length()
      val sizeMb = "%.2f".format(sizeBytes / (1024.0 * 1024.0))
      println("Release APK ${apk.name}: $sizeMb MB ($sizeBytes bytes, limit $limitMb.00 MB)")
      check(sizeBytes <= limitBytes) {
        "FAIL: Release APK ${apk.name} is $sizeMb MB, exceeding the $limitMb MB limit!"
      }
      // Guard against the armeabi-v7a instant native crash caused by arm64-only assets/omni.ja.
      ZipFile(apk).use { zip ->
        // The licenses that must travel with the app.
        listOf("GPL-3.0", "geckoview-MPL-2.0", "trove-LGPL-2.1", "android-libraries").forEach { name ->
          checkNotNull(zip.getEntry("assets/licenses/$name.txt")) {
            "FAIL: ${apk.name} is missing assets/licenses/$name.txt"
          }
        }
        val omniEntry = zip.getEntry("assets/omni.ja")
          ?: error("FAIL: ${apk.name} is missing assets/omni.ja")
        val omniBytes = zip.getInputStream(omniEntry).use { it.readBytes() }
        val omniText = String(omniBytes, Charsets.ISO_8859_1)
        val requiredPrefs = listOf(
          "arm64-v8a/greprefs.js",
          "armeabi-v7a/greprefs.js",
          "defaults/pref/arm64-v8a/geckoview-prefs.js",
          "defaults/pref/armeabi-v7a/geckoview-prefs.js"
        )
        val missing = requiredPrefs.filterNot { omniText.contains(it) }
        check(missing.isEmpty()) {
          "FAIL: ${apk.name} assets/omni.ja is missing ABI prefs: ${missing.joinToString()}"
        }
      }
    }
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // CameraX: camera preview with tap-to-focus and pinch-zoom for the pairing-code scanner.
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // Multi-ABI GeckoView AAR is required so assets/omni.ja includes per-ABI greprefs.js and
  // geckoview-prefs.js for arm64-v8a, armeabi-v7a, and x86_64 (+34 KB only). Per-ABI splits and
  // abiFilters strip unused native .so files from every APK/AAB automatically.
  implementation(libs.geckoview)
  // PeerPayload Connect: device pairing and encrypted page sharing with Shiira desktop.
  implementation(project(":peerpayload"))
  // QR codes for pairing, read from the camera and drawn: BoofCV (Apache-2.0). Pure Java, so it
  // runs on every ABI the app ships for. Pulls in trove4j (LGPL-2.1, GPL-3.0 compatible).
  implementation(libs.boofcv.recognition)
  // implementation(libs.coil.compose) // disabled: it pulled okhttp 4.12 into a minified release and broke startup
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  // implementation(libs.firebase.firestore)

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  // implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
