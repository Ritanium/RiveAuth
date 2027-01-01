plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

dependencies {
    implementation(project(":riveauth-common"))
    compileOnly("io.papermc.paper:paper-api:26.4.1.build.94-beta")
    compileOnly("net.kyori:adventure-api:5.2.0")
    compileOnly("net.kyori:adventure-text-minimessage:5.2.0")
    // Official RiveCore consumer contract: compile against the thin rive-api JAR and do not shade it.
    compileOnly(files("libs/rive-api-0.1.0-dev.jar"))
}

tasks.jar {
    archiveBaseName.set("RiveAuth-Paper")
    archiveClassifier.set("plain")
}

tasks.shadowJar {
    archiveBaseName.set("RiveAuth-Paper")
    archiveClassifier.set("")
    archiveVersion.set("")
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()
    exclude("org/sqlite/**")
    exclude("com/mysql/**")
    exclude("org/mariadb/**")
    exclude("com/zaxxer/hikari/**")
    exclude("org/bouncycastle/**")
    // Paper already provides Adventure. Shading it can make HEX Components fail to render.
    exclude("net/kyori/**")
    exclude("org/jspecify/**")
    exclude("dev/rive/**")
    relocate("org.yaml.snakeyaml", "me.ritanium.riveauth.lib.snakeyaml")
    exclude("org/slf4j/**")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}
