plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(25) }
dependencies {
    implementation(project(":storage"))
    testImplementation("junit:junit:4.13.2")
}
