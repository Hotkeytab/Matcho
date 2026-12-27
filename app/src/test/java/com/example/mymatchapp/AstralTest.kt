package com.example.mymatchapp

import com.example.mymatchapp.ui.astral.*
import com.example.mymatchapp.data.api.ApiJson
import kotlinx.serialization.decodeFromString
import org.junit.Assert.*
import org.junit.Test

class AstralTest {
    @Test fun allTenElementPairsAreSymmetric() {
        val symbols = mutableSetOf<String>()
        for (i in 0..11) for (j in 0..11) {
            val value=com.example.mymatchapp.ui.video.elementSymbol(i,j)
            assertEquals(value,com.example.mymatchapp.ui.video.elementSymbol(j,i))
            symbols.add(value)
        }
        assertEquals(10,symbols.size)
    }
    @Test fun serverValuesAndProgressAcrossLevels() {
        val sky = ApiJson.decodeFromString<Sky>("""{"state":{"day":20811,"sign":4,"xp":601,"done":["care"],"future":true},"level":24,"grade":1,"serverTime":1,"prices":{"hat":80}}""")
        assertEquals(3, sky.progress)
        assertEquals(50, sky.goal)
        assertEquals("Soléo",sky.state.name)
        assertTrue("care" in sky.state.done)
        assertEquals(80,sky.prices["hat"])
    }

    @Test fun twelveDistinctCompanions() {
        assertEquals(12,names.distinct().size)
        assertEquals(12,signs.distinct().size)
        for (i in signs.indices) assertEquals(names[i],Journey(sign=i).name)
        assertEquals("Nova",Journey(sign=3,nickname="Nova").name)
    }
}
