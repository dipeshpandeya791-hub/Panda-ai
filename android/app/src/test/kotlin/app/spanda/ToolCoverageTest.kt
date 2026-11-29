package app.spanda

import app.spanda.core.tools.ToolRegistry
import app.spanda.tools.ToolIds
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolCoverageTest {
    /** Unit tests run in the app module folder. */
    private val registry = ToolRegistry.fromJson(File("../../shared/tools.json").readText())

    @Test
    fun everyListedToolHasExactlyOneExecutor() {
        assertEquals(registry.tools.map { it.name }.sorted(), ToolIds.all.sorted())
    }
}
