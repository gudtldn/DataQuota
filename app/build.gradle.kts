import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

/**
 * 릴리즈 서명 정보입니다. 저장소 루트의 `keystore.properties`(git에 올리지 않음)가 있을 때만 읽습니다.
 * 없으면 release APK는 서명 없이 만들어지고, debug 빌드는 언제나 디버그 키로 서명됩니다.
 * 같은 앱을 덮어쓰기로 업데이트하려면 릴리즈마다 같은 키를 써야 하므로, 키 파일과 이 설정은 따로 백업해 둡니다.
 *
 * storeFile=키스토어 경로(저장소 루트 기준 또는 절대 경로)
 * storePassword=...
 * keyAlias=...
 * keyPassword=...
 */
val releaseSigning: Properties? = rootProject.file("keystore.properties")
    .takeIf { it.isFile }
    ?.let { file -> Properties().apply { file.inputStream().use { load(it) } } }

android {
    namespace = "dev.gudtldn.dataquota"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "dev.gudtldn.dataquota"
        minSdk = 30
        targetSdk = 37
        versionCode = 4
        versionName = "1.0.0-beta.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseSigning != null) {
            create("release") {
                storeFile = rootProject.file(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
            if (releaseSigning != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

room {
    // Room 스키마 JSON을 버전마다 남긴다(계획서 확정 사항). AutoMigration과 마이그레이션 테스트가 이 파일을 쓴다.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.uiautomator)
    androidTestImplementation(libs.androidx.room.testing)
    // room-migration(2.8.5)은 serialization 1.8.1을 요구하지만, androidTest 클래스패스는 debugRuntimeClasspath와
    // 일관되게 해석되고 거기서 lifecycle/savedstate가 1.7.3으로 고정해 AbstractMethodError가 납니다.
    // androidTest에서는 올릴 수 없어서 debug 런타임을 올립니다(release에는 영향이 없습니다).
    debugImplementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.9.0")
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}