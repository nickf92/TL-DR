package it.tldl.app.core.database

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every database version has its exported schema in the repository: without it, a future
 * migration could not be written or tested, and the history would be at risk.
 */
class DatabaseSchemaTest {

    private val schemaDir = File("schemas/${AppDatabase::class.java.name}")

    /** The version in @Database, which is not kept at runtime: read from the source. */
    private fun currentVersion(): Int {
        val source = File("src/main/java/it/tldl/app/core/database/AppDatabase.kt").readText()
        return Regex("""version\s*=\s*(\d+)""").find(source)!!.groupValues[1].toInt()
    }

    @Test
    fun `the schema of every version up to the current one is committed`() {
        for (version in 1..currentVersion()) {
            val schema = File(schemaDir, "$version.json")
            assertTrue("Manca lo schema ${schema.path}", schema.isFile)
            val json = schema.readText()
            assertTrue(json.contains("\"version\": $version"))
            assertTrue(json.contains("\"tableName\": \"transcriptions\""))
        }
    }

    @Test
    fun `the database exports its schema`() {
        val source = File("src/main/java/it/tldl/app/core/database/AppDatabase.kt").readText()
        assertTrue(source.contains("exportSchema = true"))
    }
}
