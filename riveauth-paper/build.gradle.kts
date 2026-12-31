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
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()
    exclude("org/sqlite/**")
    exclude("com/mysql/**")
    exclude("org/mariadb/**")
    exclude("com/zaxxer/hikari/**")
    exclude("org/bouncycastle/**")
    relocate("org.yaml.snakeyaml", "me.ritanium.riveauth.lib.snakeyaml")
    exclude("org/slf4j/**")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}
