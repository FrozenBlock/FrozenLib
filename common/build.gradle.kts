import com.possible_triangle.gradle.features.enableKotlin

plugins {
    id("net.frozenblock.triangle.common")
    id("org.quiltmc.gradle.licenser")
    checkstyle
}

checkstyle {
    configFile = rootProject.file("checkstyle.xml")
    toolVersion = "10.20.2"
}

val cloth_config_version: String by project
val toml4j_version: String by project
val xjs_data_version: String by project
val xjs_compat_version: String by project
val fresult_version: String by project
val sodium_version: String by project
val subpacks_version: String by project

common {
    accessWidener()
    enableKotlin()
}

neoForge {
    accessTransformers {} // Required for transitive AW to apply!
}

dependencies {
    // Cloth Config
    compileOnly("me.shedaniel.cloth:cloth-config:$cloth_config_version")

    // SubPacks
    compileOnly("net.frozenblock:subpacks-common:$subpacks_version")

    // Toml
    api("com.moandjiezana.toml:toml4j:$toml4j_version")

    // Jankson
    compileOnlyApi("blue.endless:jankson:1.2.3-mod-SNAPSHOT")

    // ExJson
    compileOnlyApi("org.exjson:xjs-data:0.14-infinity-compat-SNAPSHOT")
    compileOnlyApi("org.exjson:xjs-compat:$xjs_compat_version")

    // Fresult
    compileOnlyApi("com.personthecat:fresult:$fresult_version")

    // Sodium
    compileOnly("net.caffeinemc:sodium-fabric:$sodium_version")
}

val githubActions: Boolean = System.getenv("GITHUB_ACTIONS") == "true"
val licenseChecks: Boolean = githubActions

tasks {
    license {
        if (licenseChecks) {
            rule(rootProject.file("codeformat/QUILT_MODIFIED_HEADER"))
            rule(rootProject.file("codeformat/HEADER"))

            include("**//*.java")
            include("**//*.kt")
        }
    }
}

configurations {
    create("commonJava") {
        isCanBeResolved = false
        isCanBeConsumed = true
    }
    create("commonResources") {
        isCanBeResolved = false
        isCanBeConsumed = true
    }
}
