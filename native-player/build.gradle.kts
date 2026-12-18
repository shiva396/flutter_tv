plugins { id("com.android.application") version "9.3.1" }
android {
    namespace = "dev.shiva.player"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    defaultConfig {
        minSdk = 24
        targetSdk = 36
        versionCode = 16
        versionName = "0.16-dev"
    }
}
