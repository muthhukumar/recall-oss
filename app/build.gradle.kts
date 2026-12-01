import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services) apply false
}

// google-services.json is git-ignored locally and written from GOOGLE_SERVICES_JSON in CI.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// Version bumps on local APK builds (-PnoBump skips it). CI passes VERSION_CODE / VERSION_NAME instead.
val versionPropertiesFile = rootProject.file("version.properties")
val versionProps = Properties().apply { versionPropertiesFile.inputStream().use { load(it) } }
fun versionInt(key: String) = versionProps.getProperty(key).trim().toInt()
val isApkBuild = gradle.startParameter.taskNames.any { task ->
    task.lowercase().let { "assemble" in it || "bundle" in it || "package" in it }
}
// CI (release-apk.yml) passes VERSION_CODE / VERSION_NAME; local builds bump version.properties.
val ciVersionCode = System.getenv("VERSION_CODE")?.toIntOrNull()
val ciVersionName = System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() }
val bump = isApkBuild && !project.hasProperty("noBump") && ciVersionCode == null
val resolvedVersionCode = ciVersionCode ?: (versionInt("versionCode") + if (bump) 1 else 0)
val resolvedPatch = versionInt("versionPatch") + if (bump) 1 else 0
val resolvedVersionName = ciVersionName ?: "${versionInt("versionMajor")}.${versionInt("versionMinor")}.$resolvedPatch"
if (bump) {
    versionProps.setProperty("versionCode", resolvedVersionCode.toString())
    versionProps.setProperty("versionPatch", resolvedPatch.toString())
    versionPropertiesFile.outputStream().use { versionProps.store(it, "APK version, bumped on APK builds") }
}

// Release signing comes from the git-ignored keystore.properties. Create it with scripts/make-keystore.sh.
val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "com.muthukumar.recall"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.muthukumar.recall"
        minSdk = 26
        targetSdk = 36
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName
    }

    signingConfigs {
        create("release") {
            storeFile = keystoreProps.getProperty("storeFile")?.let { rootProject.file(it) }
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
