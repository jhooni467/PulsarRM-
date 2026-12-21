package org.junit
@Target(AnnotationTarget.FUNCTION) annotation class Test
@Target(AnnotationTarget.FUNCTION) annotation class After
object Assert {
    @JvmStatic fun assertTrue(c: Boolean) { if (!c) throw AssertionError("assertTrue") }
    @JvmStatic fun assertTrue(m: String, c: Boolean) { if (!c) throw AssertionError(m) }
    @JvmStatic fun assertFalse(c: Boolean) { if (c) throw AssertionError("assertFalse") }
    @JvmStatic fun assertEquals(a: Double, b: Double, d: Double) { if (!(Math.abs(a - b) <= d)) throw AssertionError("$a != $b (±$d)") }
    @JvmStatic fun assertEquals(a: Float, b: Float, d: Float) { if (!(Math.abs(a - b) <= d)) throw AssertionError("$a != $b (±$d)") }
}
