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
    mergeServiceFiles()
    relocate("com.zaxxer.hikari", "me.ritanium.riveauth.lib.hikari")
    relocate("org.yaml.snakeyaml", "me.ritanium.riveauth.lib.snakeyaml")
    relocate("org.sqlite", "me.ritanium.riveauth.lib.sqlite")
    relocate("com.mysql", "me.ritanium.riveauth.lib.mysql")
    relocate("org.mariadb", "me.ritanium.riveauth.lib.mariadb")
    relocate("org.bouncycastle", "me.ritanium.riveauth.lib.bouncycastle")
    relocate("org.slf4j", "me.ritanium.riveauth.lib.slf4j")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}
