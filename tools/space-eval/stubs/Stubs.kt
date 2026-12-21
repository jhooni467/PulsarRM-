// Stubs mínimos de Android/Media3 SOLO para compilar y ejecutar NativeAudioProcessing.kt en la JVM de escritorio.
// Reproducen la semántica de BaseAudioProcessor de Media3 1.5.1 que usa el procesador (configure/flush/queueInput/getOutput).
package android.content

interface SharedPreferences {
    fun getBoolean(key: String, def: Boolean): Boolean
    fun getInt(key: String, def: Int): Int
    fun getString(key: String, def: String?): String?
}
open class Context {
    val applicationContext: Context get() = this
    open fun getSharedPreferences(name: String, mode: Int): SharedPreferences = throw UnsupportedOperationException()
    companion object { const val MODE_PRIVATE = 0 }
}
