plugins {
    id("com.android.application")
}

android {
    namespace = "com.gooseco.gotchbible"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.gooseco.gotchbible"
        minSdk = 24
        targetSdk = 36

        val reckonVersion = rootProject.version.toString()
        versionName = reckonVersion

        // Generate versionCode from version string (e.g., 1.2.3 -> 10203)
        val versionParts = reckonVersion.split(".", "-").take(3)
        versionCode = versionParts.mapIndexed { index, part ->
            part.toIntOrNull()?.let { it * Math.pow(100.0, (2 - index).toDouble()).toInt() } ?: 0
        }.sum()

        manifestPlaceholders["appLabel"] = "@string/app_name"

        // -PtestBuild=true (the Test APK workflow): a separate app, "Gotch
        // Bible Test", that installs next to the Google Play version.
        if (providers.gradleProperty("testBuild").orNull == "true") {
            applicationIdSuffix = ".test"
            manifestPlaceholders["appLabel"] = "Gotch Bible Test"
        }
    }

    buildTypes {
        release {
            // R8 full mode (the AGP default) with code and resource shrinking.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

// Names the outputs gotch-bible-<version>-<buildType>.apk / .aab.
base {
    archivesName.set("gotch-bible-${rootProject.version}")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.activity:activity-ktx:1.13.0")
    implementation("androidx.fragment:fragment-ktx:1.9.1")
    implementation("com.google.android.material:material:1.13.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.2")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("nl.dionsegijn:konfetti-xml:2.2.0")
    implementation("com.android.billingclient:billing-ktx:9.1.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core-ktx:1.7.0")
    testImplementation("androidx.test.ext:junit-ktx:1.3.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
}
