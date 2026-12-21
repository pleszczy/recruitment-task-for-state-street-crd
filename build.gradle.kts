plugins {
    // applies java/application/GraalVM/Docker plugins, imports the Micronaut BOM, adds core deps and tasks
    id("io.micronaut.application") version "5.0.2"
    // Builds a fat jar
    id("com.gradleup.shadow") version "9.6.1"
    // build-time startup optimizations, used only by optimizedRun, optimizedJitJarAll,...
    id("io.micronaut.aot") version "5.0.2"
}

version = "0.1"
group = "com.statestreet"

repositories {
    mavenCentral()
}

dependencies {
    annotationProcessor("org.projectlombok:lombok")
    compileOnly("org.projectlombok:lombok")
    // Checks routes at compile time, e.g. the build fails if {id} in GET /reservations/{id} has no matching UUID id parameter
    annotationProcessor("io.micronaut:micronaut-http-validation")
    // Generates JSON (de)serializers at compile time for classes annotated with @Serdeable (no reflection)
    annotationProcessor("io.micronaut.serde:micronaut-serde-processor")
    annotationProcessor("io.micronaut.validation:micronaut-validation-processor")
    implementation("io.micronaut.validation:micronaut-validation")
    // JSON runtime using the generated serializers, built on Jackson's streaming parser, supports Jackson annotations
    implementation("io.micronaut.serde:micronaut-serde-jackson")
    implementation("io.micronaut:micronaut-http-client")
    runtimeOnly("ch.qos.logback:logback-classic")
    runtimeOnly("org.yaml:snakeyaml")
    testImplementation("org.junit.jupiter:junit-jupiter-params")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass = "com.statestreet.Application"
}

java {
    sourceCompatibility = JavaVersion.toVersion("27")
    targetCompatibility = JavaVersion.toVersion("27")
}

// use the GraalVM from GRAALVM_HOME/JAVA_HOME instead of searching Gradle toolchains
graalvmNative.toolchainDetection = false
graalvmNative {
    binaries {
        all {
            // enables shared off-heap memory arenas
            buildArgs.add("-H:+SharedArenaSupport")
        }
    }
}

micronaut {
    runtime("netty")
    testRuntime("junit5")
    processing {
        incremental(true)
        annotations("com.statestreet.*")
    }
    aot {
        // Only optimized* tasks use these; flags that bake the build machine's environment into the artifact
        // Converts application.yml into Java code at build time (no YAML parsing at startup)
        convertYamlToJava = true
        // Would precompute config property keys from the build machine's environment variables
        precomputeOperations = false
        // Would treat environment properties as fixed after startup
        cacheEnvironment = false
        // Checks at build time which classes/resources exist (e.g. @Requires(classes = ...)) instead of at startup
        optimizeClassLoading = true
        // Would decide the active environments (dev, test, k8s...) at build time instead of at startup
        deduceEnvironment = false
        // Sets Netty values at build time that Netty would otherwise compute slowly at startup
        optimizeNetty = true
        // Converts logback.xml into Java code at build time (no XML parsing at startup)
        replaceLogbackXml = true
    }
}

tasks.named<io.micronaut.gradle.docker.MicronautDockerfile>("dockerfile") {
    baseImage = "eclipse-temurin:27-jre"
}

// Gradle 9 fails a test task that finds no tests; this turns that off
tasks.withType<AbstractTestTask>().configureEach {
    failOnNoDiscoveredTests = false
}
