package com.ithalo.hybridcoach.core.exercises

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Item 15: every free-exercise-db exercise has a Portuguese name, and every name leads back to its own exercise. */
class CatalogNamesTest {
    private val entries = ExerciseCatalog.parseCatalog(checkNotNull(javaClass.classLoader.getResource("exercises_catalog.json")).readText())
    private val catalog = ExerciseCatalog(entries)

    @Test
    fun `the whole database is in, translated by hand`() {
        assertTrue(entries.size >= 870, "found ${entries.size}")
        assertEquals(emptyList(), entries.filter { it.autoTranslated }.map { it.nameEn })
    }

    @Test
    fun `every name and alias finds its own exercise`() {
        val wrong = entries.flatMap { e -> (listOf(e.canonicalName) + e.aliases).filter { catalog.match(it)?.id != e.id }.map { "$it -> ${catalog.match(it)?.id} (${e.id})" } }
        // English names shared by an app exercise and its free-exercise-db twin are fine: the app's wins.
        val ptWrong = wrong.filter { line -> entries.none { it.nameEn != null && line.startsWith(it.nameEn + " ->") } }
        assertEquals(emptyList(), ptWrong)
    }

    @Test
    fun `common gym names in portuguese are recognised`() {
        mapOf(
            "Remada curvada com halteres" to "fedb-bent-over-two-dumbbell-row",
            "Levantamento terra sumô" to "fedb-sumo-deadlift",
            "Tríceps coice com halter" to "fedb-tricep-dumbbell-kickback",
            "Puxada com triângulo" to "fedb-v-bar-pulldown",
            "Remo ergômetro" to "fedb-rowing-stationary",
            "Flexão diamante" to "fedb-push-ups-close-triceps-position",
            "Panturrilha no leg press" to "fedb-calf-press-on-the-leg-press-machine",
        ).forEach { (name, id) -> assertEquals(id, catalog.resolve(name)?.id, name) }
    }

    @Test
    fun `compound or isolation comes from the database`() {
        assertEquals("compound", catalog.byId("supino-reto-barra")?.mechanic)
        assertEquals("isolation", catalog.byId("fedb-tricep-dumbbell-kickback")?.mechanic)
    }
}
