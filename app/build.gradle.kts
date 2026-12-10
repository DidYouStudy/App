// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Codex AI Agent
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.kotlinCompose)
  alias(libs.plugins.kotlinSerialization)
  alias(libs.plugins.ktfmt)
  alias(libs.plugins.googleServices)
  id("jacoco")
}

// Google Maps API key: never committed. It comes from local.properties (MAP_API_KEY=...) or, on
// CI, from the MAP_API_KEY environment variable. Without it the app builds but the map is blank.
val mapsApiKey: String =
    rootProject
        .file("local.properties")
        .takeIf { it.exists() }
        ?.inputStream()
        ?.use { Properties().apply { load(it) }.getProperty("MAP_API_KEY") }
        ?: System.getenv("MAP_API_KEY")
        ?: ""

android {
  namespace = "com.android.sample"
  compileSdk = 37

  defaultConfig {
    applicationId = "com.didyoustudy.app"
    minSdk = 28
    targetSdk = 34
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    vectorDrawables { useSupportLibrary = true }
    manifestPlaceholders["MAP_API_KEY"] = mapsApiKey
  }

  signingConfigs {
    // All debug builds use the shared private team key, supplied locally or through CI secrets.
    // This key must never sign a release build.
    getByName("debug") {
      storeFile = file("private-debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(
          getDefaultProguardFile("proguard-android-optimize.txt"),
          "proguard-rules.pro",
      )
    }

    debug {
      enableUnitTestCoverage = true
      enableAndroidTestCoverage = true
    }
  }

  testCoverage { jacocoVersion = "0.8.11" }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }

  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      isReturnDefaultValues = true
    }
  }

  // Robolectric needs to be run only in debug. But its tests are placed in the shared source set
  // (test)
  // The next lines transfers the src/test/* from shared to the testDebug one
  //
  // This prevent errors from occurring during unit tests
  sourceSets.getByName("testDebug") {
    val test = sourceSets.getByName("test")

    java.directories.clear()
    java.directories.addAll(test.java.directories)
    res.directories.clear()
    res.directories.addAll(test.res.directories)
    resources.directories.clear()
    resources.directories.addAll(test.resources.directories)
  }

  sourceSets.getByName("test") {
    java.directories.clear()
    res.directories.clear()
    resources.directories.clear()
  }
}

// With AGP 9+ the JVM target is set outside the Android block.
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

sonar {
  properties {
    // Comma-separated paths to the various directories containing the *.xml JUnit report files.
    // Each path may be absolute or relative to the project base directory.
    property(
        "sonar.junit.reportPaths",
        "${layout.buildDirectory.get().asFile.absolutePath}/test-results/testDebugUnitTest/",
    )
    // Paths to xml files with Android Lint issues. If the main flavor is changed, this file will
    // have to be changed too.
    property(
        "sonar.androidLint.reportPaths",
        "${layout.buildDirectory.get().asFile.absolutePath}/reports/lint-results-debug.xml",
    )
    // Paths to JaCoCo XML coverage report files.
    property(
        "sonar.coverage.jacoco.xmlReportPaths",
        "${layout.buildDirectory.get().asFile.absolutePath}/reports/jacoco/jacocoTestReport/jacocoTestReport.xml",
    )
  }
}

// Kaspresso -> espresso-contrib -> accessibility-test-framework pulls protobuf-lite 3.0.1, whose
// GeneratedMessageLite shadows protobuf-javalite and crashes Firestore in instrumented tests.
configurations
    .matching { it.name.contains("AndroidTest", ignoreCase = true) }
    .configureEach { exclude(group = "com.google.protobuf", module = "protobuf-lite") }

dependencies {
  val composeBom = platform(libs.compose.bom)

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.material)
  implementation(libs.androidx.lifecycle.runtime.ktx)

  // ------------- Jetpack Compose ------------------
  implementation(composeBom)
  implementation(libs.compose.ui)
  implementation(libs.compose.ui.graphics)
  implementation(libs.compose.material)
  implementation(libs.compose.material.icons.extended)
  // Material Design 3
  implementation(libs.compose.material3)
  // Integration with activities
  implementation(libs.compose.activity)
  // Integration with ViewModels
  implementation(libs.compose.viewmodel)
  // Android Studio Preview support
  implementation(libs.compose.preview)

  // ---------------- Firebase -------------------
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.auth)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.storage)
  // Task.await() for suspend-based repositories
  implementation(libs.kotlinx.coroutines.play.services)

  // ------------- Google sign-in ----------------
  // Credential Manager and its Play Services provider (R8 rules ship inside the AAR)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services.auth)
  implementation(libs.googleid)

  // ------------- Location ----------------
  // Fused Location Provider behind AndroidLocationProvider (R8 rules ship inside the AAR)
  implementation(libs.play.services.location)

  // ------------- JSON parsing ----------------
  // Bundled campus locations (the library ships its own R8 rules)
  implementation(libs.kotlinx.serialization.json)

  // ------------- Map ----------------
  // Google Maps; the API key is injected into the manifest (see mapsApiKey above)
  implementation(libs.maps.compose)
  implementation(libs.play.services.maps)

  // Coil 3 loads and caches images from URLs (the profile picture)
  implementation(libs.coil.compose)
  implementation(libs.coil.network.okhttp)

  debugImplementation(libs.compose.tooling)
  debugImplementation(libs.compose.test.manifest)

  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(composeBom)
  androidTestImplementation(libs.compose.test.junit)
  androidTestImplementation(libs.kaspresso)
  androidTestImplementation(libs.kaspresso.compose)

  testImplementation(libs.junit)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.androidx.espresso.core)
  testImplementation(composeBom)
  testImplementation(libs.compose.test.junit)
  testImplementation(libs.kaspresso)
  testImplementation(libs.kaspresso.compose)
  testImplementation(libs.robolectric)
  testImplementation(libs.mockito.core)
  testImplementation(libs.mockito.kotlin)
  testImplementation(libs.coroutines.test)
}

tasks.withType<Test> {
  // All Robolectric unit tests share one test JVM, and Gradle's default 512 MB heap ran out
  // (OutOfMemoryError in CI) once the suite grew. CI runners have 16 GB of memory.
  maxHeapSize = "2g"

  // Configure Jacoco for each tests
  configure<JacocoTaskExtension> {
    isIncludeNoLocationClasses = true
    excludes = listOf("jdk.internal.*")
  }
}

tasks.register("jacocoTestReport", JacocoReport::class) {
  group = "verification"
  description =
      "Generates JaCoCo coverage reports from debug unit and available instrumented tests."
  dependsOn("testDebugUnitTest")
  mustRunAfter("testDebugUnitTest", "connectedDebugAndroidTest")

  reports {
    xml.required = true
    html.required = true
    xml.outputLocation.set(
        layout.buildDirectory.file("reports/jacoco/jacocoTestReport/jacocoTestReport.xml")
    )
  }

  val fileFilter =
      listOf(
          "**/R.class",
          "**/R$*.class",
          "**/BuildConfig.*",
          "**/Manifest*.*",
          "**/*Test*.*",
          "android/**/*.*",
      )

  val debugTree =
      fileTree(layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug")) {
        exclude(fileFilter)
      } +
          fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/debug")) { exclude(fileFilter) } +
          fileTree(layout.buildDirectory.dir("intermediates/javac/debug")) { exclude(fileFilter) }

  val mainSrc = "${project.layout.projectDirectory}/src/main/java"
  sourceDirectories.setFrom(files(mainSrc))
  classDirectories.setFrom(files(debugTree))
  executionData.setFrom(
      fileTree(layout.buildDirectory.get().asFile.absolutePath) {
        include("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec")
        include("outputs/code_coverage/**/debugAndroidTest/connected/*/*.ec")
      }
  )
}
