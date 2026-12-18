package me.akshitbansal.edgepad.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The direct build updates itself: the flag that hides the updater in the store build is on here. */
class UpdaterEnabledTest {
    // A plain JVM test cannot read a resource value, so it reads the file Gradle generates from resValue.
    private fun generated(): List<File> =
        File("build/generated/res/resValues")
            .walkTopDown()
            .filter { it.name == "gradleResValues.xml" }
            .filter {
                val path = it.path.lowercase()
                "direct" in path && "debug" in path
            }
            .toList()

    @Test
    fun theDirectDebugBuildHasTheUpdater() {
        val files = generated()
        assertTrue("no generated resValues for directDebug", files.isNotEmpty())
        val flag = Regex("""<bool name="updater_enabled">(\w+)</bool>""")
        val values = files.mapNotNull { flag.find(it.readText(Charsets.UTF_8))?.groupValues?.get(1) }
        assertEquals(listOf("true"), values.distinct())
    }
}
