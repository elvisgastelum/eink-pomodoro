import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

/**
 * Fails the build when a variant's resolved runtime classpath contains a Material artifact
 * (`com.google.android.material` or `androidx.compose.material*`). The source scan only catches
 * Material imports; this also catches Material artifacts pulled in transitively.
 */
abstract class VerifyNoMaterialDependencies : DefaultTask() {
    @get:Input
    abstract val variantName: Property<String>

    /** Selected module coordinates (`group:name:version`) of the variant's runtime classpath. */
    @get:Input
    abstract val resolvedModules: ListProperty<String>

    @TaskAction
    fun verify() {
        val offenders = resolvedModules.get().filter { coordinates ->
            val group = coordinates.substringBefore(':')
            group == "com.google.android.material" || group.startsWith("androidx.compose.material")
        }
        if (offenders.isNotEmpty()) {
            throw GradleException(
                "Material dependencies are banned (e-ink design system). " +
                    "Found on ${variantName.get()} runtime classpath: ${offenders.sorted().joinToString(", ")}",
            )
        }
    }
}

/**
 * Optional local release signing. The properties file lives outside the repo; its path comes from
 * `-PreleaseSigningProperties=<path>` or the `RELEASE_SIGNING_PROPERTIES` environment variable.
 * Required keys: `storeFile` (relative paths resolve against the file's directory), `storePassword`,
 * `keyAlias`, `keyPassword`. Without it the release build stays unsigned. See docs/RELEASING.md.
 */
val releaseSigningFile: File? = providers.gradleProperty("releaseSigningProperties")
    .filter { it.isNotBlank() }
    .orElse(providers.environmentVariable("RELEASE_SIGNING_PROPERTIES"))
    .orNull
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }
val releaseSigning: Properties? = releaseSigningFile?.let { signingFile ->
    if (!signingFile.exists()) {
        logger.warn("Release signing properties file not found: ${signingFile.path}; release build will be unsigned.")
        null
    } else {
        val text = providers.fileContents(layout.projectDirectory.file(signingFile.absolutePath)).asText.get()
        Properties().apply { load(text.reader()) }.also { props ->
            val missing = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
                .filter { props.getProperty(it).isNullOrBlank() }
            if (missing.isNotEmpty()) {
                throw GradleException(
                    "Release signing properties file ${signingFile.path} is missing keys: ${missing.joinToString(", ")}",
                )
            }
        }
    }
}

android {
    namespace = "com.elvisgastelum.einkpomodoro"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.elvisgastelum.einkpomodoro"
        minSdk = 33
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        if (releaseSigning != null && releaseSigningFile != null) {
            create("release") {
                storeFile = releaseSigningFile.parentFile.resolve(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (releaseSigning != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    lint {
        lintConfig = file("lint.xml")
    }
}

val verifyNoMaterialTasks = mutableListOf<TaskProvider<VerifyNoMaterialDependencies>>()

androidComponents {
    onVariants { variant ->
        val capitalized = variant.name.replaceFirstChar { it.uppercase() }
        val verifyTask = tasks.register<VerifyNoMaterialDependencies>("verify${capitalized}NoMaterialDependencies") {
            group = "verification"
            description = "Fails if the ${variant.name} runtime classpath contains Material artifacts."
            variantName.set(variant.name)
            resolvedModules.set(
                variant.runtimeConfiguration.incoming.resolutionResult.rootComponent.map { root ->
                    val seen = mutableSetOf<ResolvedComponentResult>()
                    val pending = ArrayDeque(listOf(root))
                    while (pending.isNotEmpty()) {
                        val component = pending.removeFirst()
                        if (!seen.add(component)) continue
                        component.dependencies
                            .filterIsInstance<ResolvedDependencyResult>()
                            .forEach { pending.add(it.selected) }
                    }
                    seen.mapNotNull { component ->
                        (component.id as? ModuleComponentIdentifier)?.let { "${it.group}:${it.module}:${it.version}" }
                    }
                },
            )
        }
        verifyNoMaterialTasks += verifyTask
        tasks.matching { it.name == "pre${capitalized}Build" }.configureEach { dependsOn(verifyTask) }
    }
}

tasks.named("check") { dependsOn(verifyNoMaterialTasks) }

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.glance.appwidget.testing)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
