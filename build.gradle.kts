import net.minecraftforge.gradle.common.util.MinecraftExtension
import org.gradle.jvm.toolchain.JavaLanguageVersion

plugins {
    java
    id("net.minecraftforge.gradle") version "6.0.+"
    id("org.spongepowered.mixin") version "0.7.+"
}

val minecraftVersion: String by project
val forgeVersion: String by project
val modGroup: String by project
val modVersion: String by project
val modId: String by project

group = modGroup
version = modVersion

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

repositories {
    mavenCentral()
}

dependencies {
    minecraft("net.minecraftforge:forge:$minecraftVersion-$forgeVersion")

    // Required for mixin annotation processing (generates refmap, etc.)
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
}

minecraft {
    mappings("official", minecraftVersion)

    runs {
        create("client") {
            workingDirectory(project.file("run"))
            property("forge.logging.console.level", "info")
            mods {
                create(modId) {
                    source(sourceSets.main.get())
                }
            }
        }
        create("server") {
            workingDirectory(project.file("run"))
            property("forge.logging.console.level", "info")
            mods {
                create(modId) {
                    source(sourceSets.main.get())
                }
            }
        }
    }
}

mixin {
    // Your mixin config file in resources
    add(sourceSets.main.get(), "$modId.refmap.json")
    config("$modId.mixins.json")
}

// Make sure the jar manifest contains the mixin config pointer (Forge reads this)
tasks.jar {
    manifest {
        attributes(
            mapOf(
                "Specification-Title" to modId,
                "Specification-Vendor" to "jack",
                "Specification-Version" to "1",
                "Implementation-Title" to project.name,
                "Implementation-Version" to project.version.toString(),
                "Implementation-Vendor" to "jack",
                "MixinConfigs" to "$modId.mixins.json"
            )
        )
    }
}
