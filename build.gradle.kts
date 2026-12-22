plugins {
    id("java")
    id("dev.architectury.loom") version("1.11-SNAPSHOT")
    id("architectury-plugin") version("3.4-SNAPSHOT")
    kotlin("jvm") version("2.2.20")
}


group = "com.cobblestead"
version = (project.findProperty("mod_version") as String?) ?: "0.0.0"

base {
    archivesName.set((project.findProperty("mod_name") as String?) ?: "Cobblestead")
}

architectury {
    platformSetupLoomIde()
    neoForge()
}

loom {
    silentMojangMappingsLicense()
}

repositories {
    mavenCentral()
    maven("https://dl.cloudsmith.io/public/geckolib3/geckolib/maven/")
    maven("https://maven.impactdev.net/repository/development/")
    maven("https://hub.spigotmc.org/nexus/content/groups/public/")
    maven("https://thedarkcolour.github.io/KotlinForForge/")
    maven("https://maven.neoforged.net/releases")
}

dependencies {
    minecraft("net.minecraft:minecraft:1.21.1")
    mappings(loom.officialMojangMappings())
    neoForge("net.neoforged:neoforge:21.1.219")

    modImplementation("com.cobblemon:neoforge:1.8.4+1.21.1")
    //Needed for cobblemon
    implementation("thedarkcolour:kotlinforforge-neoforge:5.10.0") {
        exclude("net.neoforged.fancymodloader", "loader")
    }

    // Not on a public Maven: copy these jars from a modpack into libs/ (see README).
    modCompileOnly(files("libs/cobbleworkers-neoforge-2.0.7-1.8.3.jar"))
    modCompileOnly(files("libs/ftb-teams-neoforge-2101.1.12.jar"))
    modCompileOnly(files("libs/architectury-13.0.12-neoforge.jar")) // FTB Teams' events
}


tasks.jar {
    from("LICENSE", "LICENSE-EXCEPTION.md")
}

tasks.processResources {
    inputs.property("version", project.version)

    filesMatching("META-INF/neoforge.mods.toml") {
        expand(project.properties)
    }
}

// In-game tests, built as a separate jar so players never get them.
val gametest: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
}

tasks.register<Jar>("gametestJar") {
    archiveBaseName.set("Cobblestead-gametest")
    from(gametest.output)
}
