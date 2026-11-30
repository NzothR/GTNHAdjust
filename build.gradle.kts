plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

// GTNR's Java 8 signatures reference the JVM Downgrader record stub.
val compileStub = sourceSets.create("compileStub")
sourceSets.main { compileClasspath += compileStub.output }
tasks.named("compileJava") { dependsOn(tasks.named(compileStub.compileJavaTaskName)) }
