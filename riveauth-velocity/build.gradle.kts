plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

dependencies {
    implementation(project(":riveauth-common"))
    compileOnly("com.velocitypowered:velocity-api:4.4.1")
    compileOnly("com.mojang:brigadier:1.0.18")
    compileOnly("net.kyori:adventure-api:5.2.0")
    compileOnly("net.kyori:adventure-text-minimessage:5.2.0")
    annotationProcessor("com.velocitypowered:velocity-api:4.4.1")
}

tasks.jar {
    archiveBaseName.set("RiveAuth-Velocity")
    archiveClassifier.set("plain")
}

tasks.shadowJar {
    archiveBaseName.set("RiveAuth-Velocity")
    archiveClassifier.set("")
    archiveVersion.set("")
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()
    relocate("com.zaxxer.hikari", "me.ritanium.riveauth.lib.hikari")
    relocate("org.yaml.snakeyaml", "me.ritanium.riveauth.lib.snakeyaml")
    relocate("org.bouncycastle", "me.ritanium.riveauth.lib.bouncycastle")
    // Velocity already provides Adventure. Shading it can make HEX Components fail to render.
    exclude("net/kyori/**")
    exclude("org/jspecify/**")
    exclude("org/slf4j/**")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}
