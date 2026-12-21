// PeerPayload Connect for Shiira: pairing, identities, encrypted envelopes and
// the mailbox client (from PeerPayload, Apache-2.0; see LICENSE, NOTICE and
// README.md), plus Shiira's LinkShareNode. Pure Kotlin/JVM code with no
// Android UI, so its tests run as plain JVM unit tests.
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "com.skonester.shiira.peerpayload"
  compileSdk { version = release(37) }

  defaultConfig {
    minSdk = 26
    consumerProguardFiles("consumer-rules.pro")
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  packaging {
    resources {
      // BouncyCastle's jars each carry the same JPMS/OSGi metadata.
      excludes += setOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
  }
}

dependencies {
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  api(libs.bouncycastle.bcprov)
  implementation(libs.bouncycastle.bcpkix)
  api(libs.okhttp)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}
