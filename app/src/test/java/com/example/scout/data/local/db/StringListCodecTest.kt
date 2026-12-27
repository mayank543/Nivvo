package com.example.scout.data.local.db

import org.junit.Assert.assertEquals
import org.junit.Test

class StringListCodecTest {

    @Test
    fun roundTrip_emptyList_returnsEmptyList() {
        val encoded = StringListCodec.encode(emptyList())
        assertEquals("", encoded)
        assertEquals(emptyList<String>(), StringListCodec.decode(encoded))
    }

    @Test
    fun roundTrip_preservesSpecialCharactersAndUnicode() {
        val values = listOf(
            "Nike, Adidas",
            "500–750 ml",
            "Steel\\Alloy",
            "Line1\nLine2",
            "Quotes \"and\" | pipes",
            "Separator\u001Finside",
            "₹1,500 max"
        )
        val encoded = StringListCodec.encode(values)
        assertEquals(values, StringListCodec.decode(encoded))
    }
}
