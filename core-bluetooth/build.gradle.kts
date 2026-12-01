// Android library that owns every direct interaction with the Android Bluetooth stack.
// No Compose, no UI types: this module must stay headless.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.buc.bluetooth"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":core-protocol"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    // MIT, pinned: com.github.mik3y:usb-serial-for-android:3.12.0 (see NOTICE)
    implementation(libs.usb.serial)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
