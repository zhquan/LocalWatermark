plugins {
    id("com.android.application")
}

android {
    namespace = "com.freebuff.marcaagua"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.freebuff.marcaagua"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.0.1"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Firmado con la clave local de depuración para que el APK release
            // se pueda instalar en un móvil. Para publicar, sustituye esta
            // línea por un signingConfig con tu clave privada.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    sourceSets {
        // Los tests viven en /tests, en la raíz del proyecto. Con el Kotlin
        // integrado de AGP 9 las fuentes Kotlin van en el conjunto kotlin
        // (java.srcDirs ya no las recoge).
        getByName("test") {
            kotlin.directories += "../tests"
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Robolectric necesita abrir java.io en el JDK 17 para cerrar
// ParcelFileDescriptor al leer fotos desde un ContentProvider. El jvmTarget de
// Kotlin lo toma AGP de compileOptions.targetCompatibility.
tasks.withType<Test>().configureEach {
    jvmArgs("--add-opens=java.base/java.io=ALL-UNNAMED")
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.activity:activity-ktx:1.13.0")
    implementation("androidx.exifinterface:exifinterface:1.4.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}
