package com.midori.musemod;

import android.app.Activity;

import java.lang.reflect.Method;
import java.util.function.Supplier;

// Reading the state makes Compose redraw when the setting changes. Without it, changes wait for the next redraw.
final class ComposePref {
    private final Supplier<?> read;
    private Object state;
    private Method get, set;

    ComposePref(String hook, ClassLoader loader, Supplier<?> read) {
        this.read = read;
        try {
            Hooks.require("composePref");
            Object policy = Hooks.getStaticObjectField(Hooks.findClass(Hooks.targets.getProperty("prefPolicy"), loader),
                Hooks.targets.getProperty("prefPolicyField"));
            Object created = Hooks.constructor("prefState").newInstance(policy, read.get());
            set = Hooks.method("prefSet");
            get = set.getDeclaringClass().getMethod("getValue");
            Hooks.hook(Activity.class.getDeclaredMethod("onResume"), new Hooks.Callback() {
                protected void after(Hooks.Param param) throws ReflectiveOperationException {
                    refresh();
                }
            });
            state = created;
        } catch (Throwable t) {
            Hooks.fail(hook, t);
        }
    }

    void refresh() throws ReflectiveOperationException {
        if (state != null) set.invoke(state, read.get());
    }

    Object value() throws ReflectiveOperationException {
        if (state != null) get.invoke(state);
        return read.get();
    }
}
