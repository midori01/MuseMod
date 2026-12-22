package com.midori.musemod;

import android.app.Activity;

import java.lang.reflect.Method;
import java.util.function.Supplier;

final class ComposePref {
    private final Object state;
    private final Method get;

    ComposePref(ClassLoader loader, Object initial, Supplier<?> read) throws ReflectiveOperationException {
        Hooks.require("composePref");
        Object policy = Hooks.getStaticObjectField(Hooks.findClass(Hooks.targets.getProperty("prefPolicy"), loader),
            Hooks.targets.getProperty("prefPolicyField"));
        state = Hooks.constructor("prefState").newInstance(policy, initial);
        Method set = Hooks.method("prefSet");
        get = set.getDeclaringClass().getMethod("getValue");
        Hooks.hook(Activity.class.getDeclaredMethod("onResume"), new Hooks.Callback() {
            protected void after(Hooks.Param param) throws ReflectiveOperationException {
                set.invoke(state, read.get());
            }
        });
    }

    Object value() throws ReflectiveOperationException {
        return get.invoke(state);
    }
}
