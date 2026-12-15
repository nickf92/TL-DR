pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.10.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // sherpa-onnx publishes its Android AAR on its GitHub releases; JitPack does not build every version.
        exclusiveContent {
            forRepository {
                ivy {
                    name = "sherpa-onnx GitHub releases"
                    url = java.net.URI("https://github.com/k2-fsa/sherpa-onnx/releases/download")
                    patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeModule("com.github.k2-fsa", "sherpa-onnx") }
        }
        maven { url = java.net.URI("https://jitpack.io") }
    }
}

rootProject.name = "TL;DL"
include(":app")
