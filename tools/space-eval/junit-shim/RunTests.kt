import org.junit.*
fun main(args: Array<String>) {
    var fail = 0; var total = 0
    for (cn in args) {
        val k = Class.forName(cn)
        for (m in k.declaredMethods.sortedBy { it.name }) {
            if (!m.isAnnotationPresent(Test::class.java)) continue
            val inst = k.getDeclaredConstructor().newInstance(); total++
            try { m.invoke(inst); println("  ok   ${k.simpleName}.${m.name}") }
            catch (e: java.lang.reflect.InvocationTargetException) { fail++; println("  FALLO ${k.simpleName}.${m.name}: ${e.targetException.message}") }
            finally { k.declaredMethods.filter { it.isAnnotationPresent(After::class.java) }.forEach { it.invoke(inst) } }
        }
    }
    println("$total pruebas, $fail fallos"); if (fail > 0) System.exit(1)
}
