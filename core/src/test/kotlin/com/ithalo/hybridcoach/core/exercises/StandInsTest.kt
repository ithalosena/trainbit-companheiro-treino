package com.ithalo.hybridcoach.core.exercises

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StandInsTest {
    private fun e(id: String, muscle: String, equipment: String, kind: String = "força", auto: Boolean = false) =
        CatalogEntry(id, id, emptyList(), primary = listOf(muscle), equipment = equipment, kind = kind, autoTranslated = auto)

    private val supino = e("supino-barra", "peitoral", "barra")
    private val catalog = listOf(
        supino,
        e("supino-halteres", "peitoral", "halteres"),
        e("supino-inclinado-barra", "peitoral", "barra"),
        e("crucifixo-maquina", "peitoral", "máquina", auto = true),
        e("flexao", "peitoral", "peso do corpo"),
        e("remada", "dorsal", "barra"),
        e("prancha-peito", "peitoral", "nenhum", kind = "tempo"),
    )

    @Test
    fun `the plan's alternatives come first and alone`() {
        val planned = listOf(catalog[4], catalog[1], catalog[4])
        assertEquals(listOf("flexao", "supino-halteres"), StandIns.suggest(supino, planned, catalog).map { it.id })
    }

    @Test
    fun `without them, same muscle and kind with other equipment, reviewed names first`() {
        val ids = StandIns.suggest(supino, emptyList(), catalog).map { it.id }
        assertEquals(listOf("flexao", "supino-halteres", "crucifixo-maquina"), ids)
        assertTrue("supino-inclinado-barra" !in ids)
        assertTrue("remada" !in ids)
        assertTrue("prancha-peito" !in ids)
    }

    @Test
    fun `nothing without a known muscle`() {
        assertEquals(emptyList(), StandIns.suggest(CatalogEntry("x", "X", emptyList()), emptyList(), catalog))
    }
}
