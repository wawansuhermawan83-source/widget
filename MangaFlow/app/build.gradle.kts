plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android { namespace="com.mangaflow.app"; compileSdk=35
 defaultConfig { applicationId="com.mangaflow.app"; minSdk=23; targetSdk=35; versionCode=2; versionName="1.1" }
 compileOptions { sourceCompatibility=JavaVersion.VERSION_17; targetCompatibility=JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget="17" }
}
dependencies {
 implementation("org.jsoup:jsoup:1.18.3")
 implementation("com.google.mlkit:text-recognition-japanese:16.0.1")
 implementation("com.google.mlkit:translate:17.0.3")
}
