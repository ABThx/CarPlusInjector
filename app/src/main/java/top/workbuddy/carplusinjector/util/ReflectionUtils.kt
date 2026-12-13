package top.workbuddy.carplusinjector.util

import java.lang.reflect.Field

/**
 * Reflection helpers built on plain java.lang.reflect (findClass without static-init,
 * field lookup walks the class hierarchy, access is bypassed).
 */
object ReflectionUtils {

    /** Class.forName without initializing the class. */
    fun findClass(name: String, classLoader: ClassLoader): Class<*> =
        Class.forName(name, false, classLoader)

    fun getObjectField(obj: Any, name: String): Any? =
        findField(obj.javaClass, name).get(obj)

    fun setBooleanField(obj: Any, name: String, value: Boolean) {
        findField(obj.javaClass, name).setBoolean(obj, value)
    }

    fun setObjectField(obj: Any, name: String, value: Any?) {
        findField(obj.javaClass, name).set(obj, value)
    }

    /** Create an instance via the constructor matching the given argument types. */
    fun newInstance(clazz: Class<*>, vararg args: Any?): Any {
        val ctor = clazz.declaredConstructors.firstOrNull { c ->
            c.parameterTypes.size == args.size &&
                c.parameterTypes.indices.all { i -> matches(c.parameterTypes[i], args[i]) }
        } ?: throw NoSuchMethodException(
            "no constructor in ${clazz.name} accepting ${args.size} args"
        )
        ctor.isAccessible = true
        return ctor.newInstance(*args)
    }

    /** Field lookup walking superclasses. */
    private fun findField(clazz: Class<*>, name: String): Field {
        var c: Class<*>? = clazz
        while (c != null) {
            try {
                return c.getDeclaredField(name).apply { isAccessible = true }
            } catch (_: NoSuchFieldException) {
                c = c.superclass
            }
        }
        throw NoSuchFieldException("field '$name' not found in ${clazz.name}")
    }

    private fun matches(type: Class<*>, arg: Any?): Boolean {
        if (arg == null) return !type.isPrimitive
        if (type.isInstance(arg)) return true
        if (type.isPrimitive) {
            return when (type) {
                java.lang.Integer.TYPE -> arg is Int
                java.lang.Boolean.TYPE -> arg is Boolean
                java.lang.Long.TYPE -> arg is Long
                java.lang.Float.TYPE -> arg is Float
                java.lang.Double.TYPE -> arg is Double
                java.lang.Short.TYPE -> arg is Short
                java.lang.Byte.TYPE -> arg is Byte
                java.lang.Character.TYPE -> arg is Char
                else -> false
            }
        }
        return false
    }
}
