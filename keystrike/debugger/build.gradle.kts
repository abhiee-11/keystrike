plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(25) }
dependencies {
    implementation(project(":language"))
    testImplementation("junit:junit:4.13.2")
}
