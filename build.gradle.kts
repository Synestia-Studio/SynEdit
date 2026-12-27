plugins { java }

group = "studio.synestia.synedit"
version = "0.1.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://maven.enginehub.org/repo/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.1.2.build.74-stable")
    compileOnly("com.fastasyncworldedit:FastAsyncWorldEdit-Bukkit:2.15.1")
    compileOnly("com.fastasyncworldedit:FastAsyncWorldEdit-Core:2.15.1")
}

java { toolchain.languageVersion.set(JavaLanguageVersion.of(25)) }
tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

val checks = sourceSets.create("checks") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
val verifyPatternMath = tasks.register<JavaExec>("verifyPatternMath") {
    dependsOn(tasks.named(checks.classesTaskName))
    classpath = checks.runtimeClasspath
    mainClass.set("studio.synestia.synedit.PatternMathCheck")
}
tasks.check { dependsOn(verifyPatternMath) }
