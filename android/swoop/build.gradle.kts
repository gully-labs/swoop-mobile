plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("maven-publish")
    id("signing")
}

android {
    namespace = "xyz.swoopads.sdk"
    compileSdk = 36
    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
        buildConfigField("String", "SDK_VERSION", "\"0.1.0\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true }
    lint { abortOnError = false; checkReleaseBuilds = false }
    publishing { singleVariant("release") { withSourcesJar() } }
}

// No runtime dependencies: Kotlin stdlib and the Android platform only (no Play Services, no ad id).
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20180813") // the real org.json on the JVM test classpath
}

// Publishing (NOT PUBLISHED: owner step, docs/RELEASE-CHECKLIST.md). `publishReleasePublicationToMavenLocal` writes the AAR, POM,
// sources jar and a javadoc jar (Maven Central asks for one; it is empty, the KDoc lives in the sources jar).
val emptyJavadocJar by tasks.registering(Jar::class) { archiveClassifier.set("javadoc") }
publishing {
    publications {
        register<MavenPublication>("release") {
            groupId = "xyz.swoopads"
            artifactId = "swoop-android"
            version = "0.1.0"
            afterEvaluate { from(components["release"]) }
            artifact(emptyJavadocJar)
            pom {
                name.set("Swoop Ads Android SDK")
                description.set("Swoop Ads units for Android apps: banner, native card, offers screen and opt-in rewarded video. No advertising id, no storage.")
                url.set("https://docs.swoopads.xyz/mobile/")
                licenses { license { name.set("MIT License"); url.set("https://opensource.org/license/mit") } }
                developers { developer { id.set("gully-labs"); name.set("Gully Labs"); email.set("team@gullylabs.xyz") } }
                scm {
                    url.set("https://github.com/gully-labs/swoop-mobile")
                    connection.set("scm:git:https://github.com/gully-labs/swoop-mobile.git")
                }
            }
        }
    }
}
// Signed only when the owner's key is in the build machine's Gradle properties (never in git).
signing {
    isRequired = false
    if (project.hasProperty("signing.keyId")) sign(publishing.publications["release"])
}
