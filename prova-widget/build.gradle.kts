plugins {
    alias(libs.plugins.android.application)
}

// Una finta Home per l'emulatore: posa il widget di TaskShelf e lascia toccarlo a scripts/smoke_test.py.
// Non fa parte dell'app e non si pubblica.
android {
    namespace = "it.clubaudiolibro.provawidget"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        applicationId = "it.clubaudiolibro.provawidget"
        minSdk = 33
        targetSdk = 37
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
