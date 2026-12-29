package tech.kousozo.tahoetv.desktop

import java.io.File
import java.nio.file.Files
import kotlin.concurrent.thread
import org.json.JSONObject
import tech.kousozo.tahoetv.core.DiagLog

/** ONCE's own screen recorder on a Mac (src/macos/once-screen.swift), in the browser's place. It ends with ONCE, because its input
 *  does. [over] hears its exit code, on any thread. Throws when it can't be started. */
class MacScreen(at: String, origin: String, vararg how: String, over: (Int) -> Unit) {
    private val dir: File = Files.createTempDirectory("once-screen").toFile()
    private val process: Process

    init {
        val f = File(dir, "ONCE")
        try {
            MacScreen::class.java.getResourceAsStream(NAME)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
            f.setExecutable(true)
            process = ProcessBuilder(f.path, *how).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        } catch (e: Exception) { dir.deleteRecursively(); throw e }
        process.outputStream.apply { write((JSONObject().put("at", at).put("origin", origin).toString() + "\n").toByteArray()); flush() } // not as an argument: other programs can read those
        thread(isDaemon = true, name = "once-screen") {
            process.errorStream.bufferedReader().forEachLine { DiagLog.add("cast", it.take(300)) }
            val code = process.waitFor(); dir.deleteRecursively(); over(code)
        }
    }

    /** Lets it say goodbye first. */
    fun close() { runCatching { process.outputStream.close() } }

    companion object {
        /** Nothing was chosen. */
        const val NOTHING = 3
        private const val NAME = "/macos/once-screen"

        /** macOS 14 has the picker that needs no screen recording permission; built on a Mac, so other installers lack the file. */
        val here: Boolean by lazy {
            "mac" in System.getProperty("os.name").orEmpty().lowercase() && (System.getProperty("os.version").orEmpty().substringBefore('.').toIntOrNull() ?: 0) >= 14 &&
                MacScreen::class.java.getResource(NAME) != null
        }
    }
}
