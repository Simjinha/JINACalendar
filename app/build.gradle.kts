plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "kr.nago.calendar"
    compileSdk = 34

    defaultConfig {
        applicationId = "kr.nago.calendar"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "1.1.0"
    }

    // basic: 폰에서 바로 설치. full: 곡 정보까지 읽지만 Play 프로텍트 때문에 PC(adb)로 설치
    flavorDimensions += "music"
    productFlavors { create("basic") { isDefault = true }; create("full") }

    // 서명 키는 저장소에 두지 않는다. 환경변수 KEYSTORE, KEYSTORE_PASS로 준다
    val ks = System.getenv("KEYSTORE")
    if (ks != null) signingConfigs.create("nago") {
        storeFile = file(ks); storePassword = System.getenv("KEYSTORE_PASS"); keyAlias = "nago"; keyPassword = System.getenv("KEYSTORE_PASS")
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("nago") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
