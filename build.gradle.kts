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
    // Compile-time check of routes, e.g. a {name} route variable with no matching method parameter fails the build
    annotationProcessor("io.micronaut:micronaut-http-validation")
    // Generates JSON (de)serializers at compile time for classes annotated with @Serdeable (no reflection)
    annotationProcessor("io.micronaut.serde:micronaut-serde-processor")
    annotationProcessor("io.micronaut.validation:micronaut-validation-processor")
    implementation("io.micronaut.validation:micronaut-validation")
    // JSON runtime using the generated serializers; built on Jackson's streaming parser, supports Jackson annotations, not ObjectMapper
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
        // Only optimized* tasks use these; flags that bake the build machine's environment into the artifact stay off
        // Check https://micronaut-projects.github.io/micronaut-aot/latest/guide/ for more details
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
