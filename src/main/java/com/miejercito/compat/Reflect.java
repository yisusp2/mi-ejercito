package com.miejercito.compat;

import java.lang.reflect.Method;

/** Llamadas a mods opcionales sin depender de ellos al compilar. */
final class Reflect {
    private Reflect() {}

    static Object call(String className, Object target, String method, Object... args) throws ReflectiveOperationException {
        Class<?> type = Class.forName(className);
        for (Method m : type.getMethods()) {
            if (m.getName().equals(method) && m.getParameterCount() == args.length && accepts(m, args)) {
                return m.invoke(target, args);
            }
        }
        throw new NoSuchMethodException(className + "." + method);
    }

    private static boolean accepts(Method method, Object[] args) {
        Class<?>[] types = method.getParameterTypes();
        for (int i = 0; i < args.length; i++) {
            Class<?> type = types[i];
            if (args[i] == null) continue;
            if (type == int.class) type = Integer.class;
            if (type == boolean.class) type = Boolean.class;
            if (!type.isInstance(args[i])) return false;
        }
        return true;
    }
}
