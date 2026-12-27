import com.android.build.api.artifact.SingleArtifact
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val keystoreProperties = Properties().apply {
    val propFile = rootProject.file("keystore.properties")
    if (propFile.exists()) {
        propFile.inputStream().use { load(it) }
    }
}

val appDisplayName = "GWeather"

android {
    namespace = "com.gggnet.gweather"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gggnet.gweather"
        minSdk = 24
        targetSdk = 35
        versionCode = 18 + providers.gradleProperty("ciBuildNumber").getOrElse("0").toInt()
        versionName = "1.3.0"
        resValue("string", "app_name", appDisplayName)
        // Chỉ giữ chuỗi tiếng Việt + tiếng Anh của các thư viện (androidx / Material mang theo hàng chục ngôn ngữ).
        // AGP 8.7.x dùng resourceConfigurations; androidResources.localeFilters chỉ có từ AGP 8.8.
        resourceConfigurations += listOf("vi", "en")
    }

    signingConfigs {
        create("release") {
            val storePath = keystoreProperties.getProperty("storeFile")
            if (!storePath.isNullOrBlank()) {
                storeFile = rootProject.file(storePath)
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            val releaseConfig = signingConfigs.getByName("release")
            if (releaseConfig.storeFile != null) {
                signingConfig = releaseConfig
            }
            // R8: cắt mã / tài nguyên không dùng (chủ yếu từ material-icons-extended, Compose...). Gặp lỗi lạ ở bản release thì đặt cả hai về false.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

// Giữ APK gốc cho Android Studio và xuất bản cài đặt có tên theo phiên bản.
androidComponents.onVariants { variant ->
    val suffix = variant.name.replaceFirstChar { it.uppercase() }
    val apk = variant.artifacts.get(SingleArtifact.APK)
    val version = variant.outputs.single().versionName
    val destination = layout.buildDirectory.dir("outputs/installers/${variant.name}")
    val export = tasks.register<Sync>("export${suffix}Apk") {
        val namePrefix = "${appDisplayName}_V${version.get()}"
        from(apk) { include("*.apk") }
        into(destination)
        rename { original ->
            if (original.endsWith("-unsigned.apk")) "$namePrefix-unsigned.apk" else "$namePrefix.apk"
        }
    }
    tasks.matching { it.name == "assemble$suffix" }.configureEach { dependsOn(export) }
}

dependencies {
    implementation(project(":shared"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-kotlinx-serialization:2.11.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    // play-services-location kéo theo androidx.fragment cũ (<1.3.0) làm lintVitalRelease báo lỗi InvalidFragmentVersionForActivityResult
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // Cài Baseline Profile (src/main/baseline-prof.txt) lên máy ngay lần mở đầu tiên
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}
