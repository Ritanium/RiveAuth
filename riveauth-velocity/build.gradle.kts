plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

dependencies {
    implementation(project(":riveauth-common"))
    compileOnly("com.velocitypowered:velocity-api:4.4.1")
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
    exclude("org/slf4j/**")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}
