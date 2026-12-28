package com.midori.musemod;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.icu.text.DateFormat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

// More cards below Soul and Memory on the agent's identity page, drawn with Muse's own card and button.
final class AgentFiles {
    private static final String[] NAMES = {"IDENTITY", "USER", "AGENTS", "TOOLS", "HEARTBEAT",
        "dreams/alignment/derived/ALIGNMENT_SYNTHESIS"};
    private static final int[] TITLES = {R.string.file_identity, R.string.file_user, R.string.file_agents, R.string.file_tools,
        R.string.file_heartbeat, R.string.file_alignment};
    private static final int[] ICONS = {R.drawable.ic_badge, R.drawable.ic_person, R.drawable.ic_smart_toy,
        R.drawable.ic_tune, R.drawable.ic_heartbeat, R.drawable.ic_align};
    private static final float[] HUES = {0.53f, 0.42f, 0.64f, 0.09f, 0.95f, 0.76f};
    private static final float GAP = 16f;

    private final ClassLoader loader;
    private final ApplicationInfo module;
    private final Method card = Hooks.method("filesCard");
    private final Method button = Hooks.method("filesButton");
    private final Method spacer = Hooks.method("filesSpacer");
    private final Method flow = Hooks.method("filesFlow");
    private final Method weight = Hooks.method("filesWeight");
    private final Method stat = Hooks.method("filesStat");
    private final Constructor<?> image = Hooks.constructor("filesImage");
    private final Constructor<?> painter = Hooks.constructor("filesPainter");
    private final Object modifier, spacing, files, context;
    private final Field session, info, modified;
    private final String[] titles = new String[NAMES.length];
    private final Object[] opens = new Object[NAMES.length];
    private final Object[] painters = new Object[NAMES.length];
    private final Object[] brushes = new Object[NAMES.length];
    private final Object openFolder;
    private final ComposePref shown;
    private Object folder, navigator, openFile, account;
    private Locale locale;
    private String label, subtitle;
    private int cards = -1;

    // File path to modified date, only for files that exist.
    private volatile Map<String, String> dates = Collections.emptyMap();
    private volatile Batch batch;
    private Object content;
    private Map<String, String> contentDates;
    private String contentSubtitle;

    static void install(ClassLoader loader, ApplicationInfo module) {
        Hooks.install(SettingsActivity.KEY_AGENT_FILES, "agentFiles", () -> {
            Hooks.require("session", "agentFiles");
            new AgentFiles(loader, module).hook();
        });
    }

    private AgentFiles(ClassLoader loader, ApplicationInfo module) throws ReflectiveOperationException {
        this.loader = loader;
        this.module = module;
        modifier = Hooks.getStaticObjectField(card.getParameterTypes()[1], Hooks.targets.getProperty("filesModifier"));
        spacing = Hooks.method("filesSpacing").invoke(null, GAP);
        files = Hooks.getStaticObjectField(stat.getDeclaringClass(), Hooks.targets.getProperty("filesInstance"));
        context = Hooks.getStaticObjectField(Hooks.findClass(Hooks.targets.getProperty("filesContext"), loader),
            Hooks.targets.getProperty("filesContextField"));
        session = Hooks.findField(Hooks.method("filesLoad").getDeclaringClass(), Hooks.targets.getProperty("filesSession"));
        info = Hooks.findField(Hooks.findClass(Hooks.targets.getProperty("filesResult"), loader),
            Hooks.targets.getProperty("filesInfo"));
        modified = Hooks.findField(info.getType(), Hooks.targets.getProperty("filesModified"));

        Class<?> action = card.getParameterTypes()[6];
        Method open = Hooks.findClass("kotlin.jvm.functions.Function1", loader).getMethod("invoke", Object.class);
        Method brush = Hooks.method("filesBrush");
        Constructor<?> range = Hooks.constructor("filesRange");
        Object saturation = range.newInstance(0.15f, 0.45f);
        Object brightness = range.newInstance(0.4f, 0.7f);
        for (int i = 0; i < NAMES.length; i++) {
            String file = NAMES[i] + ".md";
            opens[i] = function(action, args -> open.invoke(openFile, file));
            brushes[i] = brush.invoke(null, saturation, brightness, HUES[i]);
        }
        Method push = Hooks.method("filesPush");
        Object root = Hooks.findClass("com.facebook.aura.navigation.key.FolderViewerScreenKey", loader)
            .getConstructor(String.class).newInstance("");
        openFolder = function(action, args -> push.invoke(navigator, false, root));
        shown = new ComposePref("agentFiles", loader, () -> enabled() ? dates : null);
    }

    private static boolean enabled() {
        return MainHook.pref(SettingsActivity.KEY_AGENT_FILES, false);
    }

    private void hook() throws ReflectiveOperationException {
        Hooks.hook(Hooks.method("filesLoad"), new Hooks.Callback() {
            protected void after(Hooks.Param param) throws ReflectiveOperationException {
                Object current = session.get(param.thisObject);
                synchronized (AgentFiles.this) {
                    if (current != account) dates = Collections.emptyMap();
                    account = current;
                    batch = null;
                }
                if (enabled()) load();
            }
        });
        Method page = Hooks.method("filesPage");
        Field callback = Hooks.findField(page.getDeclaringClass(), "$onOpenFile");
        Hooks.hook(page, new Hooks.Callback() {
            protected void before(Hooks.Param param) throws ReflectiveOperationException {
                openFile = callback.get(param.thisObject);
                cards = 0;
            }

            protected void after(Hooks.Param param) {
                cards = -1;
            }
        });
        Hooks.hook(card, new Hooks.Callback() {
            protected void before(Hooks.Param param) {
                if (cards < 0) return;
                cards++;
                subtitle = (String) param.args[4];
            }
        });
        // Muse reads the bottom inset right after closing the row with its own two cards.
        Method navigation = Hooks.method("filesNavigator");
        Hooks.hook(Hooks.method("filesInset"), new Hooks.Callback() {
            protected void before(Hooks.Param param) throws Throwable {
                if (cards < 2) return;
                cards = -1;
                if (shown.value() == null) {
                    batch = null;
                    return;
                }
                if (batch == null && account != null) load();
                navigator = navigation.invoke(null, param.args[0]);
                draw(param.args[0]);
            }
        });
    }

    private void draw(Object composer) throws ReflectiveOperationException, PackageManager.NameNotFoundException {
        prepare();
        Map<String, String> found = dates;
        if (!found.isEmpty()) {
            if (contentDates != found || !Objects.equals(contentSubtitle, subtitle)) {
                contentDates = found;
                contentSubtitle = subtitle;
                content = function(flow.getParameterTypes()[5], args -> cards(args[0], args[1], found));
            }
            spacer.invoke(null, composer, modifier, GAP);
            // Two cards per row, and an odd last one takes the whole row. The final bits keep Muse's defaults for the null
            // arguments and the line limit.
            flow.invoke(null, spacing, spacing, composer, null, null, content, 2, 0, 0, 1 | 8 | 32);
        }
        spacer.invoke(null, composer, modifier, GAP);
        button.invoke(null, composer, modifier, folder, label, openFolder, 0, 0);
    }

    private Object cards(Object scope, Object composer, Map<String, String> found) throws ReflectiveOperationException {
        Method share = scope.getClass().getMethod(weight.getName(), weight.getParameterTypes());
        share.setAccessible(true);
        Object half = share.invoke(scope, modifier, 1f, true);
        for (int i = 0; i < NAMES.length; i++) {
            String date = found.get(NAMES[i]);
            if (date == null) continue;
            card.invoke(null, composer, half, painters[i], titles[i], subtitle, date, opens[i], brushes[i], 0, 0);
        }
        return null;
    }

    private void prepare() throws ReflectiveOperationException, PackageManager.NameNotFoundException {
        if (Locale.getDefault().equals(locale)) return;
        Resources resources = Hooks.app().getPackageManager().getResourcesForApplication(module);
        label = resources.getString(R.string.system_files);
        for (int i = 0; i < NAMES.length; i++) {
            titles[i] = resources.getString(TITLES[i]);
            painters[i] = icon(resources, ICONS[i]);
        }
        folder = icon(resources, R.drawable.ic_folder);
        locale = Locale.getDefault();
        contentDates = null;
    }

    private Object icon(Resources resources, int id) throws ReflectiveOperationException {
        int size = Math.round(24 * resources.getDisplayMetrics().density);
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Drawable drawable = resources.getDrawable(id, null);
        // Match the size of Muse's icons, which have less padding.
        int grow = size / 12;
        drawable.setBounds(-grow, -grow, size + grow, size + grow);
        drawable.draw(new Canvas(bitmap));
        return painter.newInstance(image.newInstance(bitmap));
    }

    private static final class Batch {
        final Map<String, String> found = new HashMap<>();
        int left = NAMES.length;
    }

    private void load() throws ReflectiveOperationException {
        Batch current = batch = new Batch();
        for (String name : NAMES) {
            Object callback = Proxy.newProxyInstance(loader, new Class<?>[]{stat.getParameterTypes()[2]}, (proxy, m, args) -> {
                switch (m.getName()) {
                    case "getContext": return context;
                    case "resumeWith": loaded(current, name, args[0]); return null;
                    case "equals": return proxy == args[0];
                    case "hashCode": return System.identityHashCode(proxy);
                    default: return "MuseMod";
                }
            });
            Object result = stat.invoke(files, account, name + ".md", callback);
            if (!"COROUTINE_SUSPENDED".equals(String.valueOf(result))) loaded(current, name, result);
        }
    }

    // Publish all dates at once, so the cards don't pop in one by one. Keep the old ones when nothing could be read.
    private void loaded(Batch current, String name, Object result) throws ReflectiveOperationException {
        if (collect(current, name, result)) shown.refresh();
    }

    private synchronized boolean collect(Batch current, String name, Object result) throws ReflectiveOperationException {
        if (info.getDeclaringClass().isInstance(result)) {
            Object details = info.get(result);
            current.found.put(name, date(details == null ? null : (String) modified.get(details)));
        }
        if (--current.left > 0 || batch != current) return false;
        if (current.found.isEmpty()) {
            batch = null;
            return false;
        }
        dates = current.found;
        return true;
    }

    private static String date(String time) {
        try {
            return time == null ? "" : DateFormat.getDateInstance(DateFormat.SHORT).format(Date.from(Instant.parse(time)));
        } catch (DateTimeParseException e) {
            return "";
        }
    }

    private interface Body {
        Object run(Object[] args) throws ReflectiveOperationException;
    }

    private Object function(Class<?> type, Body body) {
        return Proxy.newProxyInstance(loader, new Class<?>[]{type}, (proxy, m, args) -> {
            switch (m.getName()) {
                case "invoke": return body.run(args);
                case "equals": return proxy == args[0];
                case "hashCode": return System.identityHashCode(proxy);
                default: return "MuseMod";
            }
        });
    }
}
