package com.example.steps.feature.navigation

import androidx.navigation3.runtime.NavKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScreenSerializersTest {
    @Test
    fun everyScreenSubclassIsRegisteredForNavKey() {
        // The sealed serializer's "value" element lists every subclass by serial name.
        val values = Screen.serializer().descriptor.getElementDescriptor(1)
        val subclasses = (0 until values.elementsCount).map(values::getElementName)
        assertEquals(16, subclasses.size, "Screen keys changed; update this count and the SerializersModule")
        val missing = subclasses.filter { screenSerializersModule.getPolymorphic(NavKey::class, it) == null }
        assertTrue(missing.isEmpty(), "Not registered in screenSerializersModule: $missing")
    }
}
