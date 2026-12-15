import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.nihongoroad.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nihongoroad.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 47
        versionName = "1.47"
    }

    // 정식 서명 키는 저장소 밖(사용자 폴더의 .nihongoroad/keystore.properties)에 둠
    val keyProps = Properties().apply {
        val f = File(System.getProperty("user.home"), ".nihongoroad/keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        if (keyProps.getProperty("storeFile") != null) create("release") {
            storeFile = file(keyProps.getProperty("storeFile"))
            storePassword = keyProps.getProperty("storePassword")
            keyAlias = keyProps.getProperty("keyAlias")
            keyPassword = keyProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    androidResources {
        // 내용 JSON은 압축하지 않고 그대로 넣음(빠르게 읽기 위해)
        noCompress += "json"
    }
}

dependencies {
    implementation(project(":core"))
    // VOICEVOX CORE(성리나 목소리를 폰 안에서 만듦). aar와 ONNX Runtime(.so)은 공식 배포본
    implementation(files("libs/voicevoxcore-android-0.17.1.aar"))
    implementation("com.google.code.gson:gson:2.10.1")
    // 폰 안의 구글 AI(Gemini Nano)로 리나 대화
    implementation("com.google.mlkit:genai-prompt:1.0.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
