import groovy.json.JsonOutput
import java.io.DataInputStream
import java.util.zip.ZipFile

abstract class PackageRailwayLines : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val archives: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val destination: DirectoryProperty

    @TaskAction
    fun packageLines() {
        val archive = archives.files.filter { it.name.matches(Regex("[0-9]{8}\\.db")) }
            .maxByOrNull { it.name } ?: error("No versioned timetable archive found")
        val lines = linkedMapOf<String, List<List<Any>>>()
        ZipFile(archive).use { zip ->
            val entry = checkNotNull(zip.getEntry("routes.dat")) { "${archive.name} has no routes.dat" }
            DataInputStream(zip.getInputStream(entry).buffered()).use { input ->
                fun readText(): String = ByteArray(input.readUnsignedByte()).also(input::readFully)
                    .toString(Charsets.UTF_8)

                val count = input.readInt()
                check(count in 2..10_000) { "Invalid railway line count in ${archive.name}" }
                repeat(count) { index ->
                    check(input.readInt() == index) { "Invalid railway line index in ${archive.name}" }
                    val name = readText()
                    val stopCount = input.readInt()
                    check(name.isNotBlank() && stopCount in 1..10_000) { "Invalid railway line: $name" }
                    val stops = List(stopCount) {
                        val station = readText()
                        readText() // Station code
                        input.readInt() // Reserved field
                        val mileage = input.readInt()
                        check(station.isNotBlank() && mileage >= 0) { "Invalid station on railway line: $name" }
                        listOf(station, mileage)
                    }
                    // Index zero is the source table header. Train route records follow the line table.
                    if (index > 0) check(lines.put(name, stops) == null) { "Duplicate railway line: $name" }
                }
            }
        }
        val output = destination.file("llt-railway-lines.json").get().asFile
        output.parentFile.mkdirs()
        output.writeText(JsonOutput.toJson(lines))
        logger.lifecycle("Packaged ${lines.size} railway lines from ${archive.name}")
    }
}

val packageRailwayLines = tasks.register<PackageRailwayLines>("packageRailwayLines") {
    archives.from(rootProject.fileTree("data") { include("????????.db") })
    destination.set(layout.buildDirectory.dir("generated/railway-line-assets"))
}
tasks.named("preBuild") { dependsOn(packageRailwayLines) }
