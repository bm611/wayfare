import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

val rootEnv = Properties().apply {
    val file = rootProject.file("../.env.local")
    if (file.exists()) file.inputStream().use(::load)
}
val local = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}
// The Play upload key, created by scripts/android-keystore.sh. Never committed.
val uploadKey = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}

fun configured(name: String, rootName: String = name): String =
    providers.environmentVariable(name).orNull
        ?: local.getProperty(name)
        ?: rootEnv.getProperty(rootName)
        ?: ""

// Env first so CI can keep the key in secrets and materialise it to a temp path.
fun uploadKeyValue(env: String, property: String): String? =
    providers.environmentVariable(env).orNull?.takeIf { it.isNotBlank() }
        ?: uploadKey.getProperty(property)?.takeIf { it.isNotBlank() }

val uploadStoreFile = uploadKeyValue("KEYSTORE_FILE", "storeFile")?.let(::file)
val hasUploadKey = uploadStoreFile?.exists() == true

fun quoted(value: String) = "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

android {
    namespace = "com.wayfare.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.wayfare.app"
        minSdk = 26
        targetSdk = 37
        // The default is the source of truth: scripts/android-release.sh --bump
        // edits it and it is committed before tagging, so local and CI builds of a
        // commit agree. Play rejects any upload that reuses a versionCode. CI only
        // overrides versionName, from the tag.
        versionCode = providers.gradleProperty("wayfare.versionCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("wayfare.versionName").orNull ?: "0.1.0"

        buildConfigField("String", "SUPABASE_URL", quoted(configured("SUPABASE_URL", "VITE_SUPABASE_URL")))
        buildConfigField(
            "String",
            "SUPABASE_KEY",
            quoted(configured("SUPABASE_PUBLISHABLE_KEY", "VITE_SUPABASE_PUBLISHABLE_KEY")),
        )
        // The *web* OAuth client id from Google Cloud — the same one pasted into Supabase's
        // Google provider. Credential Manager mints ID tokens for it; the Android client id
        // only has to exist so Google will trust this package + signing certificate.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", quoted(configured("GOOGLE_WEB_CLIENT_ID")))
        buildConfigField(
            "String",
            "COVER_ENDPOINT",
            quoted(configured("COVER_ENDPOINT").ifBlank {
                "https://getwayfare.netlify.app/.netlify/functions/trip-cover-background"
            }),
        )
        // Reads a pasted booking into plan drafts (netlify/functions/read-booking.mts).
        buildConfigField(
            "String",
            "BOOKING_ENDPOINT",
            quoted(configured("BOOKING_ENDPOINT").ifBlank { "https://getwayfare.netlify.app/api/read-booking" }),
        )
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        // Only defined when the upload key is actually present, so a fresh clone
        // and CI without secrets can still run tests and lint.
        if (hasUploadKey) {
            create("release") {
                storeFile = uploadStoreFile
                storePassword = uploadKeyValue("KEYSTORE_PASSWORD", "storePassword")
                keyAlias = uploadKeyValue("KEY_ALIAS", "keyAlias")
                keyPassword = uploadKeyValue("KEY_PASSWORD", "keyPassword")
            }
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
            signingConfig = signingConfigs.findByName("release")
        }
    }

    packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"

    // Checked in, so a future schema change has a diff to write a migration against.
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    jvmToolchain(17)
    compilerOptions.freeCompilerArgs.addAll(
        "-Xannotation-default-target=param-property",
        // Material 3 Expressive (shapes, loading indicators, button groups, flexible
        // app bars, floating toolbars) is still behind these in material3 1.5.
        "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
        "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
    )
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.work)
    implementation(libs.ktor.android)
    implementation(libs.ktor.content.negotiation)
    implementation(libs.ktor.json)
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.compose.auth)
    implementation(libs.supabase.postgrest)
    ksp(libs.androidx.room.compiler)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.icons)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
