package com.midori.musemod;

import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;

// Before/after callbacks on top of the API 102 interceptor chain.
final class Hooks {
    private static XposedModule module;

    private Hooks() {}

    static void init(XposedModule m) {
        module = m;
    }

    static void log(String msg) {
        try {
            module.log(Log.INFO, MainHook.TAG, msg);
        } catch (Throwable t) {
            Log.i(MainHook.TAG, msg);
        }
    }

    abstract static class Callback {
        protected void before(Param param) throws Throwable {}
        protected void after(Param param) throws Throwable {}
    }

    static final class Param {
        final Object thisObject;
        final Object[] args;
        private Object result;
        private boolean returnEarly;

        Param(Object thisObject, Object[] args) {
            this.thisObject = thisObject;
            this.args = args;
        }

        Object getResult() {
            return result;
        }

        void setResult(Object result) {
            this.result = result;
            this.returnEarly = true;
        }
    }

    private static void hook(Executable executable, Callback callback) {
        executable.setAccessible(true);
        module.hook(executable).intercept(chain -> {
            Param param = new Param(chain.getThisObject(), chain.getArgs().toArray());
            callback.before(param);
            if (!param.returnEarly) {
                param.result = chain.proceed(param.args);
            }
            callback.after(param);
            return param.result;
        });
    }

    static Class<?> findClass(String name, ClassLoader cl) {
        try {
            return Class.forName(name, false, cl);
        } catch (ClassNotFoundException e) {
            throw new NoClassDefFoundError(name);
        }
    }

    static void hookAllMethods(Class<?> clazz, String name, Callback callback) {
        int hooked = 0;
        for (Method m : clazz.getDeclaredMethods()) {
            if (m.getName().equals(name)) {
                hook(m, callback);
                hooked++;
            }
        }
        if (hooked == 0) throw new NoSuchMethodError(clazz.getName() + "." + name);
    }

    static void hookAllConstructors(Class<?> clazz, Callback callback) {
        Constructor<?>[] ctors = clazz.getDeclaredConstructors();
        if (ctors.length == 0) throw new NoSuchMethodError(clazz.getName() + ".<init>");
        for (Constructor<?> c : ctors) hook(c, callback);
    }

    static void findAndHookMethod(String className, ClassLoader cl, String method, Object... typesAndCallback) throws Exception {
        findAndHookMethod(findClass(className, cl), method, cl, typesAndCallback);
    }

    static void findAndHookMethod(Class<?> clazz, String method, Object... typesAndCallback) throws Exception {
        findAndHookMethod(clazz, method, clazz.getClassLoader(), typesAndCallback);
    }

    private static void findAndHookMethod(Class<?> clazz, String method, ClassLoader cl, Object... typesAndCallback) throws Exception {
        Callback callback = (Callback) typesAndCallback[typesAndCallback.length - 1];
        Class<?>[] types = new Class<?>[typesAndCallback.length - 1];
        for (int i = 0; i < types.length; i++) {
            Object t = typesAndCallback[i];
            types[i] = t instanceof Class ? (Class<?>) t : findClass((String) t, cl);
        }
        hook(clazz.getDeclaredMethod(method, types), callback);
    }

    static Field findField(Class<?> clazz, String name) throws NoSuchFieldException {
        for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(clazz.getName() + "." + name);
    }

    static Object getStaticObjectField(Class<?> clazz, String name) {
        try {
            return findField(clazz, name).get(null);
        } catch (ReflectiveOperationException e) {
            throw new NoSuchFieldError(clazz.getName() + "." + name);
        }
    }

    static Object callMethod(Object obj, String name, Object... args) {
        for (Class<?> c = obj.getClass(); c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(name) || !typesMatch(m.getParameterTypes(), args)) continue;
                try {
                    m.setAccessible(true);
                    return m.invoke(obj, args);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        throw new NoSuchMethodError(obj.getClass().getName() + "." + name);
    }

    private static boolean typesMatch(Class<?>[] types, Object[] args) {
        if (types.length != args.length) return false;
        for (int i = 0; i < types.length; i++) {
            if (args[i] == null) {
                if (types[i].isPrimitive()) return false;
            } else if (!wrap(types[i]).isInstance(args[i])) {
                return false;
            }
        }
        return true;
    }

    private static Class<?> wrap(Class<?> t) {
        if (!t.isPrimitive()) return t;
        if (t == boolean.class) return Boolean.class;
        if (t == byte.class) return Byte.class;
        if (t == char.class) return Character.class;
        if (t == short.class) return Short.class;
        if (t == int.class) return Integer.class;
        if (t == long.class) return Long.class;
        if (t == float.class) return Float.class;
        if (t == double.class) return Double.class;
        return Void.class;
    }
}
