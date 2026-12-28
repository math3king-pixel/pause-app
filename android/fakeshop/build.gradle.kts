plugins { id("com.android.application") }

android {
    namespace = "com.jamkkanman.fakeshop"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { applicationId = "com.jamkkanman.fakeshop"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "1" }
}
