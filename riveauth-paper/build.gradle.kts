plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

dependencies {
    implementation(project(":riveauth-common"))
    compileOnly("io.papermc.paper:paper-api:26.4.1.build.94-beta")
}

tasks.jar {
    archiveBaseName.set("RiveAuth-Paper")
    archiveClassifier.set("plain")
}

tasks.shadowJar {
    archiveBaseName.set("RiveAuth-Paper")
    archiveClassifier.set("")
    archiveVersion.set("")
    mergeServiceFiles()
    relocate("org.yaml.snakeyaml", "me.ritanium.riveauth.lib.snakeyaml")
    relocate("org.bouncycastle", "me.ritanium.riveauth.lib.bouncycastle")
    relocate("org.slf4j", "me.ritanium.riveauth.lib.slf4j")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}
