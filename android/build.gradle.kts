plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val natives: Configuration by configurations.creating

android {
    namespace = "com.msse.pixelcity"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.msse.pixelcity"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    sourceSets["main"].assets.srcDirs("../assets")
    sourceSets["main"].jniLibs.srcDirs("src/main/jniLibs")

    buildTypes {
        getByName("debug") {
            isMinifyEnabled = false
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources.excludes.addAll(
            listOf("META-INF/robovm/ios/robovm.xml", "META-INF/INDEX.LIST")
        )
    }
}

dependencies {
    implementation(project(":core"))
    implementation("com.badlogicgames.gdx:gdx-backend-android:1.12.1")
    natives("com.badlogicgames.gdx:gdx-platform:1.12.1:natives-arm64-v8a")
    natives("com.badlogicgames.gdx:gdx-platform:1.12.1:natives-armeabi-v7a")
    natives("com.badlogicgames.gdx:gdx-platform:1.12.1:natives-x86_64")
}

val copyAndroidNatives = tasks.register("copyAndroidNatives") {
    doFirst {
        val out = file("src/main/jniLibs")
        out.mkdirs()
        natives.asFileTree.forEach { jar ->
            val abi = when {
                jar.name.contains("arm64-v8a") -> "arm64-v8a"
                jar.name.contains("armeabi-v7a") -> "armeabi-v7a"
                jar.name.contains("x86_64") -> "x86_64"
                jar.name.contains("x86") -> "x86"
                else -> null
            }
            if (abi != null) {
                val dir = file("src/main/jniLibs/$abi")
                dir.mkdirs()
                copy {
                    from(zipTree(jar))
                    include("*.so")
                    into(dir)
                }
            }
        }
    }
}

tasks.named("preBuild") {
    dependsOn(copyAndroidNatives)
}
