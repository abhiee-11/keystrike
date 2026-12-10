plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(25) }
dependencies {
    implementation(project(":language"))
    implementation(project(":compatibility"))
    implementation(project(":typing"))
    implementation(project(":hid"))
    testImplementation("junit:junit:4.13.2")
}
